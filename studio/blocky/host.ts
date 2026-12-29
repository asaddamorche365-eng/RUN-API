// The reference 3D engine on the phone: turns a simple "3d" story into its shot list and draws any frame
import { Engine } from "../reference/blocky-3d-story-video/template/src/engine/Engine";
import "../reference/blocky-3d-story-video/template/src/engine/programs/reel";

const W = 540, H = 720, FPS = 30;
type V3 = [number, number, number];
const SETS = ["fireStreet", "waterStreet", "kitchen", "fireCourtyard", "waterCourtyard", "volcano", "nightField"];
const LOOKS = ["DAY_SUN", "DAY_COOL", "DUSK_MAGENTA", "NIGHT_EMBER", "RAIN_OVERCAST", "FIRE_WARM", "PEACH_HIGHKEY", "INTERIOR_NEUTRAL"];
const FACES = ["neutralTalk", "laugh", "bigHappy", "angryTalk", "angryFrown", "smug", "hollowShock", "deadpan", "blank", "worried", "disgust", "scream", "nervous", "grittedAngry", "happyArcs", "dotSmile"];
const GESTURES = ["rest", "shrugOut", "wave", "handUpQuick", "pointUp", "armsUp", "castForward", "castUpBoth", "reachForward", "presentPlate", "cheerLoop"];
const HAIR = ["sidePart", "bob", "long", "ponytail", "tufts", "bun", "curly", "spikyTop", "bald", "beanie", "rainHat"];

const shade = (c: string) => "#" + [1, 3, 5].map((i) => Math.round(parseInt(c.substr(i, 2), 16) * 0.72).toString(16).padStart(2, "0")).join("");

// whatever the model writes, fall back to something that renders
const one = (v: unknown, list: string[], d = list[0]) => (list.includes(v as string) ? (v as string) : d);
const hex = (v: unknown, d: string) => (/^#[0-9a-fA-F]{6}$/.test(String(v)) ? String(v) : d);

function build(story: any) {
  const cast: Record<string, unknown> = {}, ids: Record<string, string> = {};
  Object.keys(story.cast || {}).forEach((name, i) => {
    const c = story.cast[name] || {}, shirt = hex(c.shirt, ["#f2c230", "#3a7bd5", "#d9534f", "#4caf7d"][i % 4]);
    ids[name] = "c" + i;
    cast["c" + i] = {
      skin: hex(c.skin, "#d9a27a"),
      hair: { style: one(c.hair, HAIR), color: hex(c.hairColor, "#2a2422") },
      outfit: { torso: { kind: "plain", color: shirt }, sleeves: { color: shade(shirt) }, legs: { color: hex(c.pants, "#2b3a67"), shoes: "#141826" } },
    };
  });
  if (!Object.keys(cast).length) throw new Error("cast nai");
  const shots = story.scenes.map((sc: any, i: number) => {
    const frames = Math.max(15, Math.round(sc.dur * FPS));
    const list = (sc.actors || []).filter((a: any) => ids[a.id]).slice(0, 3);
    if (!list.length) throw new Error("scene " + (i + 1) + ": actor nai");
    const xs = list.map((_: any, k: number) => (k - (list.length - 1) / 2) * 4.4);
    const z = sc.set === "kitchen" ? 2.5 : -2; // in front of the kitchen table
    const who = Math.max(0, list.findIndex((a: any) => a.id === sc.who));
    const speaks = list.some((a: any) => a.id === sc.who), words = String(sc.say || "").split(/\s+/).filter(Boolean);
    const talk: [number, number][] = words.map((_, k) => {
      // wordAt comes from the SRT sync; without it words are spread evenly
      const at = sc.wordAt, from = Math.round(at ? at[k] * FPS : (k * frames) / words.length);
      const to = Math.round(at && k + 1 < at.length ? at[k + 1] * FPS : ((k + 1) * frames) / words.length);
      return [from, Math.max(from + 1, to - 2)];
    });
    const actors = list.map((a: any, k: number) => {
      const out: any = {
        character: ids[a.id], pos: [xs[k], z], yaw: -xs[k] * 4,
        faces: [{ f: 0, v: one(a.face, FACES) }],
        clips: [{ clip: one(a.gesture, GESTURES), at: 4 }],
      };
      if (speaks && k === who) out.talk = talk;
      if (a.walk) {
        const x0 = xs[k] + (xs[k] > 0 ? 7 : -7);
        out.path = [{ f: 0, pos: [x0, z] }, { f: Math.min(frames, 45), pos: [xs[k], z] }];
        out.clips.unshift({ clip: "walk", at: -100 });
        delete out.yaw;
      }
      return out;
    });
    const shot = one(sc.shot, ["medium", "wide", "close", "whip"]);
    const x = shot === "close" ? xs[who] : 0;
    const d = shot === "close" ? 9.5 : shot === "wide" ? 22 : list.length > 2 ? 22 : list.length === 2 ? 17 : 13.5;
    const y = shot === "close" ? 3.8 : 2.8;
    const pos = (k: number): V3 => [x + (i % 2 ? 0.8 : -0.8), y + 0.7, z + d * k];
    const target: V3 = [x, y, z];
    const keys: any[] = [{ f: 0, pos: pos(1), target }, { f: frames, pos: pos(0.84), target, ease: "easeOutSine" }];
    if (shot === "whip") keys.splice(0, 1, { f: -4, pos: pos(1), target: [x + 12, y, -10] }, { f: 7, pos: pos(1), target, ease: "easeOutCubic" });
    return {
      id: "s" + i, frames, set: one(sc.set, SETS), ...(sc.set === "kitchen" ? { setParams: { chairs: [] } } : {}), look: one(sc.look, LOOKS), actors, motionBlur: "off",
      camera: { keys, ...(sc.shake ? { shake: [{ f0: 0, f1: 24, ampDeg: [0.2, 0.6], mode: "alt", decay: 0.8 }] } : {}) },
      shadow: { focus: [0, 0, z], extent: 14 },
    };
  });
  return { fps: FPS, width: W, height: H, shots, cast };
}

const canvas = document.createElement("canvas");
let engine: Engine | null = null, total = 0;
(window as any).Blocky = {
  load(story: any) {
    if (!story.scenes.length) return;
    const file = build(story);
    engine?.dispose();
    engine = new Engine(canvas, W, H, "reel", file);
    total = file.shots.reduce((n: number, s: any) => n + s.frames, 0);
  },
  frame(time: number) {
    engine!.renderFrame(Math.min(total - 1, Math.floor(time * FPS)));
    return canvas;
  },
};
