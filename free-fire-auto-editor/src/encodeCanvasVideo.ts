import { Output, Mp4OutputFormat, WebMOutputFormat, BufferTarget, CanvasSource, AudioBufferSource, Quality, canEncodeVideo, canEncodeAudio } from "mediabunny";

export async function encodeCanvasVideo(options: {
  width: number; height: number; fps: number; frameCount: number;
  drawFrame: (ctx: OffscreenCanvasRenderingContext2D, frame: number) => void | Promise<void>;
  audio?: AudioBuffer;
  onProgress?: (value: number) => void;
}) {
  if (typeof VideoEncoder === "undefined") throw new Error("Tu navegador no admite exportación de video avanzada.");
  const quality = new Quality("high");
  const plans = [
    { container: "mp4", video: "avc", audio: "aac" },
    { container: "webm", video: "vp9", audio: "opus" },
    { container: "webm", video: "vp8", audio: "opus" },
  ] as const;
  let plan: typeof plans[number] | undefined;
  for (const candidate of plans) {
    if (!(await canEncodeVideo(candidate.video, { width: options.width, height: options.height, frameRate: options.fps, quality }))) continue;
    if (options.audio && !(await canEncodeAudio(candidate.audio, { numberOfChannels: options.audio.numberOfChannels, sampleRate: options.audio.sampleRate, quality }))) continue;
    plan = candidate; break;
  }
  if (!plan) throw new Error("Este dispositivo no tiene un codificador compatible con el video.");
  const canvas = new OffscreenCanvas(options.width, options.height);
  const ctx = canvas.getContext("2d", { alpha: false });
  if (!ctx) throw new Error("No se pudo iniciar el lienzo de exportación.");
  const target = new BufferTarget();
  const format = plan.container === "mp4" ? new Mp4OutputFormat({ fastStart: "in-memory" }) : new WebMOutputFormat();
  const output = new Output({ format, target });
  const video = new CanvasSource(canvas, { codec: plan.video, quality });
  output.addVideoTrack(video, { frameRate: options.fps });
  const audio = options.audio ? new AudioBufferSource({ codec: plan.audio, quality }) : null;
  if (audio) output.addAudioTrack(audio);
  try {
    await output.start();
    if (audio && options.audio) await audio.add(options.audio);
    for (let i = 0; i < options.frameCount; i++) {
      await options.drawFrame(ctx, i);
      await video.add(i / options.fps, 1 / options.fps);
      options.onProgress?.((i + 1) / options.frameCount);
    }
    await output.finalize();
  } catch (error) {
    if (output.state !== "finalized") await output.cancel();
    throw error;
  }
  if (!target.buffer) throw new Error("La exportación quedó vacía.");
  return { blob: new Blob([target.buffer], { type: format.mimeType }), extension: plan.container };
}