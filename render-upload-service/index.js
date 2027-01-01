const express = require("express");
const cors = require("cors");
const crypto = require("crypto");
const {
  S3Client,
  CreateMultipartUploadCommand,
  UploadPartCommand,
  CompleteMultipartUploadCommand,
  AbortMultipartUploadCommand,
  ListObjectsV2Command,
} = require("@aws-sdk/client-s3");
const { getSignedUrl } = require("@aws-sdk/s3-request-presigner");
require("dotenv").config();

const app = express();

// Render sits behind one proxy hop; needed so req.ip is the real client IP
// for the /admin/verify rate limit instead of the shared proxy address.
app.set("trust proxy", 1);

app.use(cors());
app.use(express.json({ limit: "1mb" }));

const R2_ACCOUNT_ID = process.env.R2_ACCOUNT_ID;
const R2_ACCESS_KEY_ID = process.env.R2_ACCESS_KEY_ID;
const R2_SECRET_ACCESS_KEY = process.env.R2_SECRET_ACCESS_KEY;
const R2_BUCKET = process.env.R2_BUCKET || "stories";
const PART_SIZE = parseInt(process.env.PART_SIZE || "52428800", 10); // 50 MB
const URL_EXPIRY = parseInt(process.env.URL_EXPIRY || "7200", 10); // 2 hours

if (!R2_ACCOUNT_ID || !R2_ACCESS_KEY_ID || !R2_SECRET_ACCESS_KEY) {
  console.warn(
    "⚠️ Warning: Missing R2 environment variables (R2_ACCOUNT_ID, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY)."
  );
}

const s3 = new S3Client({
  region: "auto",
  endpoint: `https://${R2_ACCOUNT_ID}.r2.cloudflarestorage.com`,
  credentials: {
    accessKeyId: R2_ACCESS_KEY_ID || "",
    secretAccessKey: R2_SECRET_ACCESS_KEY || "",
  },
});

/**
 * Admin-code upload auth.
 *
 * POST /admin/verify { code } checks the code against ADMIN_UPLOAD_CODE and,
 * on success, returns a short-lived HMAC-signed session token. The upload
 * endpoints (/create, /complete, /abort, /list) require that token as
 * "Authorization: Bearer <token>". No Firebase / user auth is involved;
 * anonymous app use is unaffected (it never calls these endpoints).
 *
 * Env:
 *   ADMIN_UPLOAD_CODE     (required) the admin code entered in the app.
 *   ADMIN_SESSION_SECRET  (optional) signing secret for session tokens.
 *                         Falls back to ADMIN_UPLOAD_CODE when unset, so
 *                         rotating the code also invalidates old sessions.
 */
const ADMIN_UPLOAD_CODE = process.env.ADMIN_UPLOAD_CODE || "";
const ADMIN_SESSION_SECRET = process.env.ADMIN_SESSION_SECRET || ADMIN_UPLOAD_CODE;
const ADMIN_SESSION_TTL_MS = 4 * 60 * 60 * 1000; // 4 hours
const VERIFY_MAX_FAILURES = 5;
const VERIFY_WINDOW_MS = 15 * 60 * 1000; // 15 minutes

if (!ADMIN_UPLOAD_CODE) {
  console.warn(
    "⚠️ Warning: ADMIN_UPLOAD_CODE is not set. Upload endpoints will refuse all requests (503) until it is configured."
  );
}

// Constant-time string comparison that also hides length differences.
function timingSafeStringEqual(a, b) {
  const hashA = crypto.createHash("sha256").update(String(a)).digest();
  const hashB = crypto.createHash("sha256").update(String(b)).digest();
  return crypto.timingSafeEqual(hashA, hashB);
}

function signAdminSession(nowMs) {
  const payload = {
    sub: "admin",
    iat: nowMs,
    exp: nowMs + ADMIN_SESSION_TTL_MS,
  };
  const payloadPart = Buffer.from(JSON.stringify(payload)).toString("base64url");
  const signature = crypto
    .createHmac("sha256", ADMIN_SESSION_SECRET)
    .update(payloadPart)
    .digest("base64url");
  return { token: `${payloadPart}.${signature}`, expiresAt: payload.exp };
}

function isValidAdminSession(token, nowMs) {
  if (!token || typeof token !== "string") return false;
  const parts = token.split(".");
  if (parts.length !== 2) return false;
  const [payloadPart, signature] = parts;
  const expected = crypto
    .createHmac("sha256", ADMIN_SESSION_SECRET)
    .update(payloadPart)
    .digest("base64url");
  if (!timingSafeStringEqual(signature, expected)) return false;
  try {
    const payload = JSON.parse(Buffer.from(payloadPart, "base64url").toString("utf8"));
    return payload.sub === "admin" && typeof payload.exp === "number" && payload.exp > nowMs;
  } catch {
    return false;
  }
}

// Failed /admin/verify attempts per IP: ip -> { count, resetAt }.
const verifyFailures = new Map();

function pruneVerifyFailures(nowMs) {
  if (verifyFailures.size < 10000) return;
  for (const [ip, entry] of verifyFailures) {
    if (entry.resetAt <= nowMs) verifyFailures.delete(ip);
  }
}

app.post("/admin/verify", (req, res) => {
  if (!ADMIN_UPLOAD_CODE) {
    return res.status(503).json({ error: "Admin upload auth is not configured on the server" });
  }

  const nowMs = Date.now();
  const ip = req.ip || req.socket?.remoteAddress || "unknown";
  pruneVerifyFailures(nowMs);

  const existing = verifyFailures.get(ip);
  if (existing && existing.resetAt > nowMs && existing.count >= VERIFY_MAX_FAILURES) {
    const retryAfterSeconds = Math.ceil((existing.resetAt - nowMs) / 1000);
    res.set("Retry-After", String(retryAfterSeconds));
    return res.status(429).json({
      error: "Too many failed admin code attempts. Try again later.",
      retryAfterSeconds,
    });
  }

  const code = req.body?.code;
  const ok =
    typeof code === "string" && code.length > 0 && timingSafeStringEqual(code, ADMIN_UPLOAD_CODE);

  if (!ok) {
    const entry =
      existing && existing.resetAt > nowMs
        ? existing
        : { count: 0, resetAt: nowMs + VERIFY_WINDOW_MS };
    entry.count += 1;
    verifyFailures.set(ip, entry);
    return res.status(401).json({ error: "Incorrect admin code" });
  }

  verifyFailures.delete(ip);
  const { token, expiresAt } = signAdminSession(nowMs);
  res.json({
    success: true,
    token,
    expiresAt,
    expiresIn: Math.floor(ADMIN_SESSION_TTL_MS / 1000),
  });
});

// Middleware protecting the upload endpoints with the admin session token.
function requireAdmin(req, res, next) {
  if (!ADMIN_UPLOAD_CODE) {
    return res.status(503).json({ error: "Admin upload auth is not configured on the server" });
  }
  const header = req.get("authorization") || "";
  const token = header.startsWith("Bearer ") ? header.slice("Bearer ".length).trim() : "";
  if (!isValidAdminSession(token, Date.now())) {
    return res.status(401).json({
      error: "Admin session required. Unlock uploads with the admin code and retry.",
    });
  }
  next();
}

// Health check endpoint
app.get("/", (req, res) => {
  res.json({
    status: "ok",
    service: "Cloudflare R2 Presigned Multipart Upload Service",
    bucket: R2_BUCKET,
    partSizeMb: Math.round(PART_SIZE / (1024 * 1024)),
  });
});

/**
 * 1. POST /create
 * Body: { filename, contentType, fileSize }
 * Returns: { uploadId, key, partSize, partCount, parts: [{ partNumber, url }] }
 */
app.post("/create", requireAdmin, async (req, res) => {
  try {
    const { filename, contentType, fileSize } = req.body;
    if (!filename || !fileSize) {
      return res.status(400).json({ error: "Missing filename or fileSize" });
    }

    const sanitizedFilename = filename.replace(/[^a-zA-Z0-9._-]/g, "_");
    const key = `videos/${Date.now()}-${sanitizedFilename}`;

    const createCommand = new CreateMultipartUploadCommand({
      Bucket: R2_BUCKET,
      Key: key,
      ContentType: contentType || "video/mp4",
    });

    const createResponse = await s3.send(createCommand);
    const uploadId = createResponse.UploadId;

    const partCount = Math.ceil(fileSize / PART_SIZE) || 1;
    const parts = [];

    for (let partNumber = 1; partNumber <= partCount; partNumber++) {
      const uploadPartCommand = new UploadPartCommand({
        Bucket: R2_BUCKET,
        Key: key,
        UploadId: uploadId,
        PartNumber: partNumber,
      });

      const presignedUrl = await getSignedUrl(s3, uploadPartCommand, {
        expiresIn: URL_EXPIRY,
      });

      parts.push({
        partNumber,
        url: presignedUrl,
      });
    }

    console.log(
      `Initiated uploadId: ${uploadId} for key: ${key} (${partCount} parts)`
    );

    res.json({
      uploadId,
      key,
      partSize: PART_SIZE,
      partCount,
      parts,
    });
  } catch (error) {
    console.error("Error in /create:", error);
    res.status(500).json({ error: error.message || "Failed to initiate multipart upload" });
  }
});

/**
 * 2. POST /complete
 * Body: { key, uploadId, parts / etags: [{ partNumber, etag }] }
 * Returns: { success: true, key, url }
 */
app.post("/complete", requireAdmin, async (req, res) => {
  try {
    const { key, uploadId, parts, etags } = req.body;
    const partsList = parts || etags;

    if (!key || !uploadId || !Array.isArray(partsList) || partsList.length === 0) {
      return res.status(400).json({
        error: "Missing required fields: key, uploadId, or parts/etags array",
      });
    }

    const formattedParts = partsList.map((p) => ({
      PartNumber: p.partNumber || p.PartNumber,
      ETag: p.etag || p.ETag,
    }));

    // S3 requires parts to be sorted by PartNumber ascending
    formattedParts.sort((a, b) => a.PartNumber - b.PartNumber);

    const completeCommand = new CompleteMultipartUploadCommand({
      Bucket: R2_BUCKET,
      Key: key,
      UploadId: uploadId,
      MultipartUpload: {
        Parts: formattedParts,
      },
    });

    const completeResponse = await s3.send(completeCommand);
    console.log(`Completed upload for key: ${key}`);

    const publicUrl = process.env.R2_PUBLIC_DOMAIN
      ? `https://${process.env.R2_PUBLIC_DOMAIN}/${key}`
      : `https://${R2_ACCOUNT_ID}.r2.cloudflarestorage.com/${R2_BUCKET}/${key}`;

    res.json({
      success: true,
      key,
      url: publicUrl,
      location: completeResponse.Location || publicUrl,
    });
  } catch (error) {
    console.error("Error in /complete:", error);
    res.status(500).json({ error: error.message || "Failed to complete multipart upload" });
  }
});

/**
 * 3. POST /abort
 * Body: { key, uploadId }
 * Returns: { success: true, message }
 */
app.post("/abort", requireAdmin, async (req, res) => {
  try {
    const { key, uploadId } = req.body;
    if (!key || !uploadId) {
      return res.status(400).json({ error: "Missing key or uploadId" });
    }

    const abortCommand = new AbortMultipartUploadCommand({
      Bucket: R2_BUCKET,
      Key: key,
      UploadId: uploadId,
    });

    await s3.send(abortCommand);
    console.log(`Aborted multipart upload for key: ${key}, uploadId: ${uploadId}`);

    res.json({
      success: true,
      message: "Multipart upload successfully aborted",
    });
  } catch (error) {
    console.error("Error in /abort:", error);
    res.status(500).json({ error: error.message || "Failed to abort multipart upload" });
  }
});

/**
 * 4. GET /list
 * Query: prefix (optional, e.g. "videos/" or "covers/")
 * Returns: { objects: [{ key, size, lastModified }] }
 */
app.get("/list", requireAdmin, async (req, res) => {
  try {
    const prefix = req.query.prefix || "";
    const listCommand = new ListObjectsV2Command({
      Bucket: R2_BUCKET,
      Prefix: prefix,
      MaxKeys: 100,
    });
    const listResponse = await s3.send(listCommand);
    const objects = (listResponse.Contents || []).map((item) => ({
      key: item.Key,
      size: item.Size,
      lastModified: item.LastModified,
      url: process.env.R2_PUBLIC_DOMAIN
        ? `https://${process.env.R2_PUBLIC_DOMAIN}/${item.Key}`
        : `https://${R2_ACCOUNT_ID}.r2.cloudflarestorage.com/${R2_BUCKET}/${item.Key}`,
    }));
    res.json({ count: objects.length, objects });
  } catch (error) {
    console.error("Error in /list:", error);
    res.status(500).json({ error: error.message || "Failed to list bucket objects" });
  }
});

const PORT = process.env.PORT || 3000;
app.listen(PORT, () => {
  console.log(`R2 Upload Service listening on port ${PORT}`);
});
