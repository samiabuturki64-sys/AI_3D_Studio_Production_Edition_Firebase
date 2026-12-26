import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue, Timestamp } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { defineSecret, defineString } from "firebase-functions/params";
import { logger } from "firebase-functions";

initializeApp();
const db = getFirestore();
const bucket = getStorage().bucket();
const tripoKey = defineSecret("TRIPO_API_KEY");
const tripoModel = defineString("TRIPO_MODEL", { default: "v3.1-20260211" });
const REGION = "europe-west1";
const TRIPO_BASE = "https://openapi.tripo3d.com/v3";

type Mode = "TEXT" | "IMAGE";
type TripoTask = {
  code?: number;
  message?: string;
  data?: {
    task_id?: string;
    status?: string;
    progress?: number;
    output?: { model_url?: string; rendered_image_url?: string };
    credits_consumed?: number;
  };
};

function requireUser(request: { auth?: { uid: string } | null; app?: unknown }) {
  if (!request.auth?.uid) throw new HttpsError("unauthenticated", "Sign in is required.");
  if (!request.app) throw new HttpsError("failed-precondition", "App Check verification is required.");
  return request.auth.uid;
}

async function tripo(path: string, method: "GET" | "POST", body?: unknown): Promise<TripoTask> {
  const response = await fetch(`${TRIPO_BASE}${path}`, {
    method,
    headers: {
      Authorization: `Bearer ${tripoKey.value()}`,
      ...(body ? { "Content-Type": "application/json" } : {})
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
    signal: AbortSignal.timeout(45_000)
  });
  const payload = await response.json() as TripoTask;
  if (!response.ok || (payload.code !== undefined && payload.code !== 0)) {
    logger.error("Tripo API request failed", { status: response.status, code: payload.code });
    throw new HttpsError("failed-precondition", "3D provider rejected the request. Check provider balance and model settings.");
  }
  return payload;
}

function utcDayKey(): string {
  return new Date().toISOString().slice(0, 10);
}

async function reserveQuota(uid: string, mode: Mode, taskId: string) {
  const profile = db.collection("users").doc(uid);
  const day = utcDayKey();
  // Internal quota units are NOT provider credits or USD. Tune these in Firestore config.
  const units = mode === "IMAGE" ? 2 : 1;
  const configSnap = await db.doc("system/config").get();
  const config = configSnap.data() ?? {};
  const dailyLimit = Number(config.dailyUnitLimit ?? 5);
  const maxActive = Number(config.maxActiveTasks ?? 2);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(profile);
    const data = snap.data() ?? {};
    const usage = data.usageDay === day ? Number(data.usageUnits ?? 0) : 0;
    const active = Number(data.activeTasks ?? 0);
    if (usage + units > dailyLimit) throw new HttpsError("resource-exhausted", "Daily generation quota reached.");
    if (active >= maxActive) throw new HttpsError("resource-exhausted", "Too many active generation tasks.");
    tx.set(profile, {
      usageDay: day,
      usageUnits: usage + units,
      activeTasks: active + 1,
      updatedAt: FieldValue.serverTimestamp()
    }, { merge: true });
    tx.set(db.collection("quotaReservations").doc(taskId), {
      uid, units, status: "reserved", createdAt: FieldValue.serverTimestamp()
    });
  });
  return units;
}

async function releaseReservation(taskId: string, uid: string, refund: boolean) {
  const ref = db.collection("quotaReservations").doc(taskId);
  await db.runTransaction(async (tx) => {
    const reservation = await tx.get(ref);
    if (!reservation.exists || reservation.get("status") !== "reserved") return;
    const units = Number(reservation.get("units") ?? 0);
    const userRef = db.collection("users").doc(uid);
    const user = await tx.get(userRef);
    const data = user.data() ?? {};
    const updates: Record<string, unknown> = {
      activeTasks: Math.max(0, Number(data.activeTasks ?? 1) - 1),
      updatedAt: FieldValue.serverTimestamp()
    };
    if (refund && data.usageDay === utcDayKey()) {
      updates.usageUnits = Math.max(0, Number(data.usageUnits ?? 0) - units);
    }
    tx.set(userRef, updates, { merge: true });
    tx.update(ref, { status: refund ? "refunded" : "consumed", finishedAt: FieldValue.serverTimestamp() });
  });
}

export const createModelTask = onCall(
  { region: REGION, enforceAppCheck: true, secrets: [tripoKey], timeoutSeconds: 60 },
  async (request) => {
    const uid = requireUser(request);
    const input = request.data as { prompt?: string; mode?: Mode; imageStoragePath?: string; title?: string };
    const mode = input.mode === "IMAGE" ? "IMAGE" : "TEXT";
    const prompt = String(input.prompt ?? "").trim().slice(0, 1200);
    if (mode === "TEXT" && prompt.length < 5) throw new HttpsError("invalid-argument", "Prompt must contain at least 5 characters.");
    let imageUrl: string | undefined;
    if (mode === "IMAGE") {
      const path = String(input.imageStoragePath ?? "");
      if (!path.startsWith(`users/${uid}/inputs/`) || path.includes("..")) {
        throw new HttpsError("invalid-argument", "A valid owned image upload is required.");
      }
      const imageFile = bucket.file(path);
      const [metadata] = await imageFile.getMetadata();
      const contentType = String(metadata.contentType ?? "");
      if (!contentType.match(/^image\/(png|jpeg|webp)$/) || Number(metadata.size ?? 0) > 20 * 1024 * 1024) {
        throw new HttpsError("invalid-argument", "Unsupported image type or size.");
      }
      const [signedUrl] = await imageFile.getSignedUrl({
        action: "read",
        expires: Date.now() + 15 * 60 * 1000
      });
      imageUrl = signedUrl;
    }

    const localId = db.collection("tasks").doc().id;
    await reserveQuota(uid, mode, localId);
    try {
      const payload = mode === "TEXT"
        ? { prompt, model: tripoModel.value(), texture: true, pbr: true, texture_quality: "standard" }
        : { input: imageUrl, model: tripoModel.value(), texture: true, pbr: true, texture_quality: "standard", face_limit: 50000 };
      const created = await tripo(mode === "TEXT" ? "/generation/text-to-model" : "/generation/image-to-model", "POST", payload);
      const providerTaskId = created.data?.task_id;
      if (!providerTaskId) throw new Error("Provider did not return a task id.");
      await db.collection("tasks").doc(localId).set({
        uid, mode, prompt, title: String(input.title ?? prompt).slice(0, 100),
        imageStoragePath: input.imageStoragePath ?? null,
        provider: "tripo", providerTaskId, status: "queued", progress: 0,
        quotaReservationId: localId, createdAt: FieldValue.serverTimestamp()
      });
      return { taskId: localId, status: "queued" };
    } catch (error) {
      await releaseReservation(localId, uid, true);
      logger.error("Failed to create provider task", error);
      throw new HttpsError("unavailable", "Could not start 3D generation. Please try again.");
    }
  }
);

export const getModelTask = onCall(
  { region: REGION, enforceAppCheck: true, secrets: [tripoKey], timeoutSeconds: 120, memory: "1GiB" },
  async (request) => {
    const uid = requireUser(request);
    const taskId = String((request.data as { taskId?: string }).taskId ?? "");
    if (!/^[A-Za-z0-9_-]{10,80}$/.test(taskId)) throw new HttpsError("invalid-argument", "Invalid task id.");
    const ref = db.collection("tasks").doc(taskId);
    const snap = await ref.get();
    if (!snap.exists || snap.get("uid") !== uid) throw new HttpsError("not-found", "Task not found.");
    if (snap.get("status") === "success") {
      await releaseReservation(taskId, uid, false);
      return { status: "success", progress: 100, storagePath: snap.get("storagePath"), assetId: snap.get("assetId") };
    }
    if (["failed", "cancelled"].includes(String(snap.get("status")))) {
      await releaseReservation(taskId, uid, true);
      return { status: snap.get("status"), progress: snap.get("progress") ?? 0 };
    }

    const providerTaskId = String(snap.get("providerTaskId"));
    const result = await tripo(`/tasks/${encodeURIComponent(providerTaskId)}`, "GET");
    const providerData = result.data ?? {};
    const status = String(providerData.status ?? "running");
    const progress = Math.max(0, Math.min(100, Number(providerData.progress ?? 0)));
    if (status === "success") {
      const modelUrl = providerData.output?.model_url;
      if (!modelUrl || !modelUrl.startsWith("https://")) throw new HttpsError("data-loss", "Provider returned an invalid model URL.");
      const modelResponse = await fetch(modelUrl, { signal: AbortSignal.timeout(90_000) });
      if (!modelResponse.ok) throw new HttpsError("unavailable", "Could not download generated model.");
      const bytes = Buffer.from(await modelResponse.arrayBuffer());
      if (bytes.length < 16 || bytes.length > 150 * 1024 * 1024) throw new HttpsError("data-loss", "Generated model size is invalid.");
      const assetId = taskId;
      const storagePath = `users/${uid}/assets/${assetId}/model.glb`;
      await bucket.file(storagePath).save(bytes, {
        resumable: false,
        metadata: { contentType: "model/gltf-binary", cacheControl: "private,max-age=3600" }
      });
      const assetRef = db.collection("assets").doc(assetId);
      await assetRef.set({
        uid, taskId, title: snap.get("title"), prompt: snap.get("prompt"),
        format: "glb", storagePath, sizeBytes: bytes.length,
        providerCredits: Number(providerData.credits_consumed ?? 0),
        createdAt: FieldValue.serverTimestamp()
      });
      await ref.update({
        status: "success", progress: 100, storagePath, assetId,
        providerCredits: Number(providerData.credits_consumed ?? 0),
        completedAt: FieldValue.serverTimestamp()
      });
      const inputPath = snap.get("imageStoragePath");
      if (typeof inputPath === "string" && inputPath.startsWith(`users/${uid}/inputs/`)) {
        await bucket.file(inputPath).delete({ ignoreNotFound: true });
      }
      await releaseReservation(taskId, uid, false);
      return { status: "success", progress: 100, storagePath, assetId };
    }
    if (["failed", "cancelled", "banned", "expired"].includes(status)) {
      await ref.update({ status: "failed", providerStatus: status, progress });
      const inputPath = snap.get("imageStoragePath");
      if (typeof inputPath === "string" && inputPath.startsWith(`users/${uid}/inputs/`)) {
        await bucket.file(inputPath).delete({ ignoreNotFound: true });
      }
      await releaseReservation(taskId, uid, true);
      return { status: "failed", progress };
    }
    await ref.update({ status: status === "queued" ? "queued" : "running", progress, checkedAt: FieldValue.serverTimestamp() });
    return { status, progress };
  }
);

export const createExportTask = onCall(
  { region: REGION, enforceAppCheck: true, secrets: [tripoKey], timeoutSeconds: 60 },
  async (request) => {
    const uid = requireUser(request);
    const { assetId, format } = request.data as { assetId?: string; format?: string };
    const target = String(format ?? "").toUpperCase();
    if (!assetId || !["GLTF", "FBX", "OBJ", "STL"].includes(target)) {
      throw new HttpsError("invalid-argument", "Supported formats: GLTF, FBX, OBJ, STL.");
    }
    const asset = await db.collection("assets").doc(assetId).get();
    if (!asset.exists || asset.get("uid") !== uid) throw new HttpsError("not-found", "Asset not found.");
    const sourceTask = await db.collection("tasks").doc(String(asset.get("taskId"))).get();
    const providerTaskId = sourceTask.get("providerTaskId");
    if (!providerTaskId) throw new HttpsError("failed-precondition", "Source task is unavailable.");
    const exportId = db.collection("exports").doc().id;
    await reserveQuota(uid, "TEXT", exportId);
    let response: TripoTask;
    try {
      response = await tripo("/models/convert", "POST", { input: providerTaskId, format: target });
    } catch (error) {
      await releaseReservation(exportId, uid, true);
      throw error;
    }
    const providerExportId = response.data?.task_id;
    if (!providerExportId) {
      await releaseReservation(exportId, uid, true);
      throw new HttpsError("unavailable", "Provider did not return an export task id.");
    }
    try {
      await db.collection("exports").doc(exportId).set({
        uid, assetId, format: target, providerTaskId: providerExportId,
        status: "queued", createdAt: FieldValue.serverTimestamp()
      });
    } catch (error) {
      await releaseReservation(exportId, uid, true);
      throw error;
    }
    return { exportId, format: target, status: "queued" };
  }
);


export const getExportTask = onCall(
  { region: REGION, enforceAppCheck: true, secrets: [tripoKey], timeoutSeconds: 120, memory: "1GiB" },
  async (request) => {
    const uid = requireUser(request);
    const exportId = String((request.data as { exportId?: string }).exportId ?? "");
    if (!/^[A-Za-z0-9_-]{10,80}$/.test(exportId)) throw new HttpsError("invalid-argument", "Invalid export id.");
    const ref = db.collection("exports").doc(exportId);
    const snap = await ref.get();
    if (!snap.exists || snap.get("uid") !== uid) throw new HttpsError("not-found", "Export task not found.");
    if (snap.get("status") === "success") {
      await releaseReservation(exportId, uid, false);
      return { status: "success", storagePath: snap.get("storagePath"), format: snap.get("format") };
    }
    if (["failed", "cancelled"].includes(String(snap.get("status")))) {
      await releaseReservation(exportId, uid, true);
      return { status: "failed" };
    }
    const providerTaskId = String(snap.get("providerTaskId"));
    const result = await tripo(`/tasks/${encodeURIComponent(providerTaskId)}`, "GET");
    const data = result.data ?? {};
    const status = String(data.status ?? "running");
    if (status === "success") {
      const url = data.output?.model_url;
      if (!url?.startsWith("https://")) throw new HttpsError("data-loss", "Provider export URL is invalid.");
      const response = await fetch(url, { signal: AbortSignal.timeout(90_000) });
      if (!response.ok) throw new HttpsError("unavailable", "Could not download converted model.");
      const bytes = Buffer.from(await response.arrayBuffer());
      if (!bytes.length || bytes.length > 150 * 1024 * 1024) throw new HttpsError("data-loss", "Converted file size is invalid.");
      const format = String(snap.get("format")).toLowerCase();
      const storagePath = `users/${uid}/exports/${exportId}/asset.${format.toLowerCase()}`;
      const contentType = format === "glb" ? "model/gltf-binary" : format === "gltf" ? "model/gltf+json" : "application/octet-stream";
      await bucket.file(storagePath).save(bytes, { resumable: false, metadata: { contentType, cacheControl: "private,max-age=3600" } });
      await ref.update({
        status: "success", storagePath, sizeBytes: bytes.length,
        providerCredits: Number(data.credits_consumed ?? 0),
        completedAt: FieldValue.serverTimestamp()
      });
      await releaseReservation(exportId, uid, false);
      return { status: "success", storagePath, format };
    }
    if (["failed", "cancelled", "banned", "expired"].includes(status)) {
      await ref.update({ status: "failed", providerStatus: status });
      await releaseReservation(exportId, uid, true);
      return { status: "failed" };
    }
    await ref.update({ status, progress: Number(data.progress ?? 0), checkedAt: FieldValue.serverTimestamp() });
    return { status, progress: Number(data.progress ?? 0) };
  }
);


export const deleteCloudAsset = onCall(
  { region: REGION, enforceAppCheck: true },
  async (request) => {
    const uid = requireUser(request);
    const assetId = String((request.data as { assetId?: string }).assetId ?? "");
    if (!/^[A-Za-z0-9_-]{10,80}$/.test(assetId)) throw new HttpsError("invalid-argument", "Invalid asset id.");
    const assetRef = db.collection("assets").doc(assetId);
    const asset = await assetRef.get();
    if (!asset.exists || asset.get("uid") !== uid) throw new HttpsError("not-found", "Asset not found.");
    const paths: string[] = [];
    const modelPath = asset.get("storagePath");
    if (typeof modelPath === "string" && modelPath.startsWith(`users/${uid}/assets/`)) paths.push(modelPath);
    const exports = await db.collection("exports").where("uid", "==", uid).where("assetId", "==", assetId).get();
    for (const exportDoc of exports.docs) {
      const exportPath = exportDoc.get("storagePath");
      if (typeof exportPath === "string" && exportPath.startsWith(`users/${uid}/exports/`)) paths.push(exportPath);
      await exportDoc.ref.delete();
    }
    await Promise.all(paths.map((path) => bucket.file(path).delete({ ignoreNotFound: true })));
    await assetRef.delete();
    return { deleted: true };
  }
);

export const getUsageSummary = onCall(
  { region: REGION, enforceAppCheck: true },
  async (request) => {
    const uid = requireUser(request);
    const [user, config] = await Promise.all([
      db.collection("users").doc(uid).get(),
      db.doc("system/config").get()
    ]);
    const data = user.data() ?? {};
    const cfg = config.data() ?? {};
    return {
      usageDay: data.usageDay ?? utcDayKey(),
      usageUnits: data.usageDay === utcDayKey() ? Number(data.usageUnits ?? 0) : 0,
      dailyUnitLimit: Number(cfg.dailyUnitLimit ?? 5),
      activeTasks: Number(data.activeTasks ?? 0)
    };
  }
);

export const getAdminUsage = onCall(
  { region: REGION, enforceAppCheck: true },
  async (request) => {
    const uid = requireUser(request);
    const token = request.auth?.token as Record<string, unknown>;
    if (token.admin !== true) throw new HttpsError("permission-denied", "Administrator role required.");
    const since = Timestamp.fromMillis(Date.now() - 30 * 24 * 60 * 60 * 1000);
    const [tasks, exports] = await Promise.all([
      db.collection("tasks").where("createdAt", ">=", since).limit(5000).get(),
      db.collection("exports").where("createdAt", ">=", since).limit(5000).get()
    ]);
    let completed = 0;
    let failed = 0;
    let providerCredits = 0;
    tasks.forEach((doc) => {
      if (doc.get("status") === "success") completed += 1;
      if (doc.get("status") === "failed") failed += 1;
      providerCredits += Number(doc.get("providerCredits") ?? 0);
    });
    exports.forEach((doc) => {
      if (doc.get("status") === "success") completed += 1;
      if (doc.get("status") === "failed") failed += 1;
      providerCredits += Number(doc.get("providerCredits") ?? 0);
    });
    return { total: tasks.size + exports.size, completed, failed, providerCredits, periodDays: 30, requestedBy: uid };
  }
);


export const cleanupStaleTasks = onSchedule(
  { region: REGION, schedule: "every 30 minutes", timeZone: "Etc/UTC" },
  async () => {
    const cutoff = Timestamp.fromMillis(Date.now() - 2 * 60 * 60 * 1000);
    const stale = await db.collection("tasks")
      .where("createdAt", "<", cutoff)
      .where("status", "in", ["queued", "running"])
      .limit(100)
      .get();
    for (const doc of stale.docs) {
      const uid = String(doc.get("uid"));
      await doc.ref.update({ status: "failed", providerStatus: "timeout", finishedAt: FieldValue.serverTimestamp() });
      await releaseReservation(doc.id, uid, true);
      const inputPath = doc.get("imageStoragePath");
      if (typeof inputPath === "string" && inputPath.startsWith(`users/${uid}/inputs/`)) {
        await bucket.file(inputPath).delete({ ignoreNotFound: true });
      }
    }
    const staleExports = await db.collection("exports")
      .where("createdAt", "<", cutoff)
      .where("status", "in", ["queued", "running"])
      .limit(100)
      .get();
    for (const doc of staleExports.docs) {
      const uid = String(doc.get("uid"));
      await doc.ref.update({ status: "failed", providerStatus: "timeout", finishedAt: FieldValue.serverTimestamp() });
      await releaseReservation(doc.id, uid, true);
    }
  }
);
