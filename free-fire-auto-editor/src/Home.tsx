import { useEffect, useRef, useState } from "react";
import { Capacitor, registerPlugin } from "@capacitor/core";
import { encodeCanvasVideo } from "./encodeCanvasVideo";
import styles from "./Home.module.css";

type Moment = { time: number; score: number; start: number; end: number };
type NativeExportEvent = { type: "progress" | "completed" | "error"; progress: number; uri?: string; error?: string };
type NativeExportPlugin = {
  beginUpload(): Promise<void>;
  appendUploadChunk(options: { data: string }): Promise<void>;
  startExport(options: { startMs: number; endMs: number }): Promise<void>;
  startMontage(options: { clipsJson: string }): Promise<void>;
  addListener(eventName: "exportEvent", listener: (event: NativeExportEvent) => void): Promise<{ remove(): Promise<void> }>;
};
const NativeExport = registerPlugin<NativeExportPlugin>("NativeExport");
const fmt = (n: number) => `${Math.floor(n / 60).toString().padStart(2,"0")}:${Math.floor(n % 60).toString().padStart(2,"0")}`;

export default function Home() {
  const videoRef = useRef<HTMLVideoElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const [file, setFile] = useState<File | null>(null);
  const [url, setUrl] = useState("");
  const [duration, setDuration] = useState(0);
  const [moments, setMoments] = useState<Moment[]>([]);
  const [selected, setSelected] = useState(0);
  const [analyzing, setAnalyzing] = useState(false);
  const [progress, setProgress] = useState(0);
  const [exporting, setExporting] = useState(false);
  const autoFilter = "brightness(104%) contrast(116%) saturate(125%)";
  const [start, setStart] = useState(0);
  const [end, setEnd] = useState(0);
  const [message, setMessage] = useState("Importá una partida para empezar.");
  const applyAutoFinish = (ctx: CanvasRenderingContext2D, width: number, height: number) => {
    ctx.save();
    ctx.filter = "none";
    const vignette = ctx.createRadialGradient(width / 2, height / 2, Math.min(width, height) * 0.28, width / 2, height / 2, Math.max(width, height) * 0.72);
    vignette.addColorStop(0, "rgba(0,0,0,0)");
    vignette.addColorStop(1, "rgba(4,8,20,0.22)");
    ctx.fillStyle = vignette;
    ctx.fillRect(0, 0, width, height);
    ctx.restore();
  };

  useEffect(() => () => { if (url) URL.revokeObjectURL(url); }, [url]);
  useEffect(() => {
    const video = videoRef.current;
    const canvas = canvasRef.current;
    if (!video || !canvas || !url) return;
    const draw = () => {
      if (!video.videoWidth) return;
      canvas.width = video.videoWidth; canvas.height = video.videoHeight;
      const ctx = canvas.getContext("2d");
      if (!ctx) return;
      ctx.filter = autoFilter;
      ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
      applyAutoFinish(ctx, canvas.width, canvas.height);
    };
    video.addEventListener("seeked", draw);
    draw();
    return () => video.removeEventListener("seeked", draw);
  }, [url]);

  const importFile = (f?: File) => {
    if (!f) return;
    if (!f.type.startsWith("video/")) { setMessage("Elegí un archivo de video."); return; }
    if (url) URL.revokeObjectURL(url);
    setFile(f); setUrl(URL.createObjectURL(f)); setMoments([]); setSelected(0);
    setMessage("Video cargado. Ya podés analizar los momentos destacados.");
  };

  const exportMontage = async (clips: Moment[]) => {
    if (!file || clips.length === 0) throw new Error('No se encontraron clips para montar.');
    if (!Capacitor.isNativePlatform()) throw new Error('La exportación automática del montaje está disponible en la APK Android.');
    setExporting(true); setProgress(0); setMessage('Preparando todos los recortes automáticamente…');
    try {
    await NativeExport.beginUpload();
    const chunkSize = 256 * 1024;
    for (let offset = 0; offset < file.size; offset += chunkSize) {
      const bytes = new Uint8Array(await file.slice(offset, offset + chunkSize).arrayBuffer());
      let binary = ''; for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
      await NativeExport.appendUploadChunk({ data: btoa(binary) });
      setProgress(Math.min(20, Math.round(((offset + bytes.length) / file.size) * 20)));
    }
    const clipsJson = JSON.stringify(clips.map(m => ({ startMs: Math.round(m.start * 1000), endMs: Math.round(m.end * 1000) })));
    setMessage('Uniendo ' + clips.length + ' clips y aplicando la mejora visual…');
    await new Promise<void>(async (resolve, reject) => {
      const listener = await NativeExport.addListener('exportEvent', event => {
        if (event.type === 'progress') setProgress(20 + Math.round(event.progress * 0.8));
        if (event.type === 'completed') { setProgress(100); setMessage('¡Montaje terminado! Se guardó en Movies / FF Auto Editor.'); listener.remove(); resolve(); }
        if (event.type === 'error') { listener.remove(); reject(new Error(event.error || 'No se pudo crear el montaje.')); }
      });
      try { await NativeExport.startMontage({ clipsJson }); }
      catch (error) { await listener.remove(); reject(error); }
    });
    } finally { setExporting(false); }
  };
  const analyze = async () => {
    const video = videoRef.current;
    if (!video || !duration) return;
    setAnalyzing(true); setMoments([]); setProgress(0);
    setMessage("Analizando la partida y separando posibles jugadas…");
    const probe = document.createElement("canvas"); probe.width = 320; probe.height = 180;
    const ctx = probe.getContext("2d", { willReadFrequently: true });
    if (!ctx) { setAnalyzing(false); return; }
    const candidateTimes: number[] = [];
    const oldTime = video.currentTime;
    // Keep the analysis bounded on long recordings while sampling often enough
    // to notice short kill-feed updates.
    const step = Math.max(0.16, duration / 900);
    let previousHud: number[] | null = null;
    let previousRed = 0;
    let lastCandidate = -10;
    try {
      for (let t = 0; t < duration; t += step) {
        video.currentTime = t;
        await new Promise<void>((resolve, reject) => {
          const done = () => { cleanup(); resolve(); };
          const fail = () => { cleanup(); reject(new Error("No se pudo leer un fotograma.")); };
          const cleanup = () => {
            video.removeEventListener("seeked", done);
            video.removeEventListener("error", fail);
          };
          video.addEventListener("seeked", done, { once: true });
          video.addEventListener("error", fail, { once: true });
          if (Math.abs(video.currentTime - t) < 0.015 && video.readyState >= 2) done();
        });
        ctx.drawImage(video, 0, 0, probe.width, probe.height);
        const frame = ctx.getImageData(0, 0, probe.width, probe.height).data;
        // Sample the upper-right kill-feed area, avoiding the outermost edge.
        const x0 = Math.floor(probe.width * .54), y0 = Math.floor(probe.height * .035);
        const x1 = probe.width - 3, y1 = Math.floor(probe.height * .48);
        let changed = 0, compared = 0, red = 0;
        const hud: number[] = [];
        for (let y = y0; y < y1; y += 2) {
          for (let x = x0; x < x1; x += 2) {
            const p = (y * probe.width + x) * 4;
            const r = frame[p], g = frame[p + 1], bl = frame[p + 2];
            hud.push(r, g, bl);
            if (r > 150 && r > g * 1.45 && r > bl * 1.2) red++;
          }
        }
        if (previousHud) {
          for (let i = 0; i < hud.length; i += 3) {
            const delta = Math.abs(hud[i] - previousHud[i]) +
              Math.abs(hud[i + 1] - previousHud[i + 1]) +
              Math.abs(hud[i + 2] - previousHud[i + 2]);
            if (delta > 110) changed++;
            compared++;
          }
        }
        const hudChange = compared ? changed / compared : 0;
        const redSignal = red / Math.max(1, hud.length / 3);
        const redJump = Math.max(0, redSignal - previousRed);
        // These are visual candidates only; they are grouped to avoid making
        // several tiny clips from one continuous fight.
        const candidate = hudChange > .085 || (redJump > .045 && redSignal > .055);
        if (candidate && t - lastCandidate > 0.9) {
          candidateTimes.push(t);
          lastCandidate = t;
        }
        previousHud = hud;
        previousRed = redSignal;
        setProgress(Math.min(99, Math.round(t / duration * 100)));
      }
      // Split candidates into compact moments instead of merging an extended fight.
      const groups: number[][] = [];
      for (const t of candidateTimes) {
        const last = groups[groups.length - 1];
        if (last && t - last[last.length - 1] <= 2.4) last.push(t);
        else groups.push([t]);
      }
      const found: Moment[] = groups.map(group => {
        const first = group[0];
        const last = group[group.length - 1];
        const clipStart = Math.max(0, first - 3.2, last - 9.5);
        return {
          time: last,
          score: group.length,
          start: clipStart,
          end: Math.min(duration, last + 2.2, clipStart + 12)
        };
      }).filter(m => m.end - m.start >= 2.5);
      setMoments(found); setSelected(0);
      if (found.length) {
        setStart(found[0].start); setEnd(found[0].end);
        setMessage('Detectamos ' + found.length + ' posibles jugadas. Preparando el montaje automáticamente…');
        await exportMontage(found);
      } else {
        setMessage("No aparecieron señales claras en el registro de bajas. El detector todavía puede necesitar calibración según la posición del HUD de tu partida.");
      }
    } catch {
      setMessage("No se pudo analizar este video. Probá nuevamente con el archivo original.");
    } finally {
      video.currentTime = oldTime;
      setAnalyzing(false);
      setProgress(100);
    }
  };

  const chooseMoment = (i: number) => { const m = moments[i]; setSelected(i); setStart(m.start); setEnd(m.end); if (videoRef.current) videoRef.current.currentTime = m.time; };

  const exportClip = async () => {
    const video = videoRef.current;
    if (!video || !file || end <= start) return;
    setExporting(true); setProgress(0); setMessage(Capacitor.isNativePlatform() ? "Preparando exportación nativa…" : "Preparando exportación…");
    const sourceWidth = video.videoWidth || 1280, sourceHeight = video.videoHeight || 720;
    const scale = Math.min(1, 1920 / Math.max(sourceWidth, sourceHeight));
    const width = Math.max(2, Math.round(sourceWidth * scale / 2) * 2);
    const height = Math.max(2, Math.round(sourceHeight * scale / 2) * 2), fps = 30;
    const frameCount = Math.max(1, Math.ceil((end-start)*fps));
    const previousTime = video.currentTime;
    const previousRate = video.playbackRate;
    const wasPaused = video.paused;
    try {
      if (Capacitor.isNativePlatform()) {
        setMessage("Preparando el video para el motor nativo de Android…");
        await NativeExport.beginUpload();
        const chunkSize = 256 * 1024;
        for (let offset = 0; offset < file.size; offset += chunkSize) {
          const bytes = new Uint8Array(await file.slice(offset, offset + chunkSize).arrayBuffer());
          let binary = "";
          for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
          await NativeExport.appendUploadChunk({ data: btoa(binary) });
          setProgress(Math.min(15, Math.round(((offset + bytes.length) / file.size) * 15)));
        }
        setMessage("Android está procesando el clip en segundo plano…");
        await new Promise<void>(async (resolve, reject) => {
          const listener = await NativeExport.addListener("exportEvent", event => {
            if (event.type === "progress") setProgress(event.progress);
            if (event.type === "completed") {
              setProgress(100);
              setMessage("¡Clip MP4 guardado en la galería, en la carpeta Movies / FF Auto Editor!");
              listener.remove();
              resolve();
            }
            if (event.type === "error") {
              listener.remove();
              reject(new Error(event.error || "No se pudo exportar el clip."));
            }
          });
          try {
            await NativeExport.startExport({ startMs: Math.round(start * 1000), endMs: Math.round(end * 1000) });
          } catch (error) {
            await listener.remove();
            reject(error);
          }
        });
        return;
      }
      let audio: AudioBuffer | undefined;
      const AudioContextClass = window.AudioContext || (window as typeof window & { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (AudioContextClass) {
        try {
          const audioContext = new AudioContextClass();
          const decoded = await audioContext.decodeAudioData(await file.arrayBuffer());
          const from = Math.min(decoded.length, Math.floor(start * decoded.sampleRate));
          const to = Math.min(decoded.length, Math.floor(end * decoded.sampleRate));
          if (to > from) {
            audio = audioContext.createBuffer(decoded.numberOfChannels, to - from, decoded.sampleRate);
            for (let channel = 0; channel < decoded.numberOfChannels; channel++) {
              audio.copyToChannel(decoded.getChannelData(channel).slice(from, to), channel);
            }
          }
          await audioContext.close();
        } catch { setMessage("No se pudo leer el audio; voy a exportar el video sin sonido."); }
      }
      // Seek only once, then read decoded frames in sequence. Repeated per-frame
      // seeks force the phone to restart decoding hundreds of times.
      video.pause();
      video.currentTime = start;
      await new Promise<void>(resolve => video.addEventListener("seeked", () => resolve(), { once: true }));
      video.playbackRate = 1;
      await video.play();
      let lastPresentedTime = start - 1;
      const waitForPresentedFrame = async (target: number) => {
        const frameVideo = video as HTMLVideoElement & {
          requestVideoFrameCallback?: (callback: (now: number, metadata: { mediaTime: number }) => void) => number;
        };
        if (frameVideo.requestVideoFrameCallback) {
          while (lastPresentedTime + 0.0005 < target) {
            await new Promise<void>(resolve => {
              frameVideo.requestVideoFrameCallback!((_now, metadata) => {
                lastPresentedTime = metadata.mediaTime;
                resolve();
              });
            });
          }
        } else {
          while (video.currentTime + 0.0005 < target) {
            await new Promise<void>(resolve => requestAnimationFrame(() => resolve()));
          }
        }
      };
      const result = await encodeCanvasVideo({ width, height, fps, frameCount, audio,
        onProgress: p => setProgress(Math.round(p*100)),
        drawFrame: async (ctx, frame) => {
          const t = start + frame/fps;
          await waitForPresentedFrame(t);
          ctx.filter=autoFilter;
          ctx.drawImage(video, 0, 0, width, height);
          applyAutoFinish(ctx, width, height);
        }
      });
      const a=document.createElement("a"); a.href=URL.createObjectURL(result.blob); a.download=`free-fire-clip-${Date.now()}.${result.extension}`; a.click(); URL.revokeObjectURL(a.href);
      setMessage(result.extension === "mp4" ? "¡Clip MP4 exportado! El archivo original sigue intacto." : "Tu navegador exportó WebM porque no ofrece codificación MP4. El original sigue intacto.");
    } catch (e) { setMessage(e instanceof Error ? e.message : "No se pudo exportar el clip."); }
    finally {
      video.pause();
      video.playbackRate = previousRate;
      video.currentTime = previousTime;
      if (!wasPaused) { try { await video.play(); } catch { /* El usuario puede reanudar manualmente. */ } }
      setExporting(false);
    }
  };

  return <main className={styles.app}>
    <header className={styles.header}><div className={styles.brand}><div className={styles.logo}>FF</div><div><span className={styles.kicker}>CREATOR STUDIO</span><h1>FF <b>AUTO EDITOR</b></h1></div></div><span className={styles.version}>AUTO</span></header>
    <section className={styles.hero}><div><p className={styles.eyebrow}>EDICIÓN AUTOMÁTICA</p><h2>Tu partida.<br/><em>Un montaje listo.</em></h2><p className={styles.sub}>Elegí el video y nosotros hacemos el resto.</p></div><div className={styles.heroMark}>✦</div></section>
    <section className={styles.panel}>
      <div className={styles.sectionHead}><div><span className={styles.step}>ÚNICO PASO</span><h3>Seleccioná tu partida</h3></div><span className={styles.status}>{file ? 'VIDEO LISTO' : 'SIN VIDEO'}</span></div>
      <label className={styles.drop}><input type="file" accept="video/*" onChange={e=>importFile(e.target.files?.[0])}/><span className={styles.uploadIcon}>＋</span><strong>{file ? file.name : 'Elegir video'}</strong><small>{file ? (file.size/1024/1024).toFixed(1)+' MB · '+fmt(duration) : 'Tocá acá para seleccionar tu partida'}</small></label>
      <video ref={videoRef} src={url || undefined} controls playsInline className={styles.sourceVideo} onLoadedMetadata={e=>{const d=e.currentTarget.duration;setDuration(d);setEnd(d);}} />
      <button className={styles.primary} disabled={!url||analyzing||exporting} onClick={analyze}>{analyzing ? 'ANALIZANDO '+progress+'%' : exporting ? 'CREANDO TU MONTAJE '+progress+'%' : '✦ EDITAR AUTOMÁTICAMENTE'}</button>
      {(analyzing||exporting) && <div className={styles.progress}><i style={{width:progress+'%'}}/></div>}
    </section>
    <div className={styles.message} role="status">{message}</div>
    <footer>FF AUTO EDITOR <span>SELECCIONÁ · EDITÁ · COMPARTÍ</span></footer>
  </main>;
}
