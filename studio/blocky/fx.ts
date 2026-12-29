// Babylon.js (glow effects) and PlayCanvas (objects, showcase). Every frame is a pure function of t.
import { Engine } from "@babylonjs/core/Engines/engine";
import { Scene } from "@babylonjs/core/scene";
import { ArcRotateCamera } from "@babylonjs/core/Cameras/arcRotateCamera";
import { GlowLayer } from "@babylonjs/core/Layers/glowLayer";
import { StandardMaterial } from "@babylonjs/core/Materials/standardMaterial";
import { Color3, Color4 } from "@babylonjs/core/Maths/math.color";
import { Vector3 } from "@babylonjs/core/Maths/math.vector";
import { CreateSphere } from "@babylonjs/core/Meshes/Builders/sphereBuilder";
import { CreateTorus } from "@babylonjs/core/Meshes/Builders/torusBuilder";
import { CreatePolyhedron } from "@babylonjs/core/Meshes/Builders/polyhedronBuilder";
import * as pc from "playcanvas";
import * as CANNON from "cannon-es";
import gsap from "gsap";
import { shader, initPixi, pixiFrame } from "./extra";

const W = 540, H = 720;
export const BABYLON = ["galaxy", "portal", "burst"], PLAY = ["coins", "tower", "cube", "crash"];
const rnd = (i: number) => { const x = Math.sin(i * 127.1 + 311.7) * 43758.5453; return x - Math.floor(x); };
const ease = (p: number) => 1 - Math.pow(1 - Math.max(0, Math.min(1, p)), 3);
type Draw = (t: number) => void;
export type Spec = { kind: string; colors: string[]; values: number[]; glsl?: string; logo?: HTMLImageElement; overlay: boolean };

const bCanvas = document.createElement("canvas");
bCanvas.width = W; bCanvas.height = H;
let bEngine: Engine | null = null, bScene: Scene | null = null, bDraw: Draw | null = null, bKey: Spec | null = null;

function babylonScene(spec: Spec) {
  if (!bEngine) {
    bEngine = new Engine(bCanvas, true, { preserveDrawingBuffer: true }, false);
    bEngine.getCaps().parallelShaderCompile = undefined; // compile at once, or the first frame comes out empty
  }
  bScene?.dispose();
  const scene = (bScene = new Scene(bEngine));
  // overlays render on black so that "screen" blending keeps only the light
  scene.clearColor = spec.overlay ? new Color4(0, 0, 0, 1) : new Color4(0.02, 0.02, 0.06, 1);
  const cam = new ArcRotateCamera("c", -Math.PI / 2, 1.25, 16, Vector3.Zero(), scene);
  cam.fovMode = ArcRotateCamera.FOVMODE_VERTICAL_FIXED;
  new GlowLayer("g", scene, { blurKernelSize: 48 }).intensity = spec.overlay ? 0.6 : 1.1;
  const mats = spec.colors.map((c, i) => {
    const m = new StandardMaterial("m" + i, scene);
    m.disableLighting = true; m.emissiveColor = Color3.FromHexString(c);
    return m;
  });
  const N = spec.kind === "portal" ? 9 : spec.kind === "burst" ? 110 : 320;
  const meshes = Array.from({ length: N }, (_, i) => {
    const m = spec.kind === "portal" ? CreateTorus("t" + i, { diameter: 2 + i, thickness: 0.09, tessellation: 64 }, scene)
      : spec.kind === "burst" ? CreatePolyhedron("p" + i, { type: 1, size: 0.12 + rnd(i) * 0.22 }, scene)
      : CreateSphere("s" + i, { diameter: 0.07 + rnd(i) * 0.16, segments: 6 }, scene);
    m.material = mats[i % mats.length];
    return m;
  });
  bDraw = (t) => {
    meshes.forEach((m, i) => {
      if (spec.kind === "portal") {
        m.rotation.set(Math.PI / 2 + Math.sin(t * 1.3 + i * 0.5) * 0.35, 0, Math.cos(t * 0.9 + i * 0.4) * 0.35);
        m.scaling.setAll(ease(t * 1.6 - i * 0.08));
      } else if (spec.kind === "burst") {
        const a = rnd(i) * 6.283, b = rnd(i + 1) * 3.1416, r = ease(t / 1.4) * (2 + rnd(i + 2) * 7) + t * 0.25;
        m.position.set(r * Math.sin(b) * Math.cos(a), r * Math.cos(b) - t * t * 0.12, r * Math.sin(b) * Math.sin(a));
        m.rotation.set(t * 3 * rnd(i), t * 2 * rnd(i + 3), 0);
      } else {
        const r = 0.4 + rnd(i) * 7, a = (i % 3) * 2.094 + r * 0.75 + t * (1.6 / (1 + r * 0.3));
        m.position.set(Math.cos(a) * r, (rnd(i + 5) - 0.5) * 1.2 / (1 + r * 0.3), Math.sin(a) * r);
      }
    });
    cam.alpha = -Math.PI / 2 + t * 0.12;
    cam.radius = (spec.kind === "portal" ? 22 : 19) - ease(t / 3) * 3;
    scene.render();
  };
}

const pCanvas = document.createElement("canvas");
pCanvas.width = W; pCanvas.height = H;
let app: pc.Application | null = null, pRoot: pc.Entity | null = null, pDraw: Draw | null = null, pKey: Spec | null = null;

function playScene(spec: Spec) {
  if (!app) {
    app = new pc.Application(pCanvas, { graphicsDeviceOptions: { preserveDrawingBuffer: true, alpha: false } });
    app.setCanvasResolution(pc.RESOLUTION_FIXED, W, H);
    app.scene.ambientLight = new pc.Color(0.35, 0.35, 0.45);
  }
  pRoot?.destroy();
  const root = (pRoot = new pc.Entity());
  app.root.addChild(root);
  const add = (name: string, type: string, data: object) => { const e = new pc.Entity(name); e.addComponent(type, data); root.addChild(e); return e; };
  const cam = add("cam", "camera", { clearColor: spec.overlay ? new pc.Color(0, 0, 0) : new pc.Color(0.03, 0.03, 0.08), fov: 45 });
  add("sun", "light", { type: "directional", intensity: 1.4 }).setEulerAngles(45, 35, 0);
  add("rim", "light", { type: "directional", intensity: 0.8, color: new pc.Color().fromString(spec.colors[1]) }).setEulerAngles(-30, -140, 0);
  const mat = (c: string, glow = 0.15, map?: HTMLImageElement) => {
    const m = new pc.StandardMaterial();
    m.diffuse = new pc.Color().fromString(c);
    m.emissive = new pc.Color().fromString(c);
    m.emissiveIntensity = glow;
    m.gloss = 0.7; m.useMetalness = true; m.metalness = 0.3;
    if (map) {
      const tex = new pc.Texture(app!.graphicsDevice, { width: map.naturalWidth, height: map.naturalHeight });
      tex.setSource(map);
      m.diffuse = new pc.Color(1, 1, 1); m.diffuseMap = tex; m.emissive = new pc.Color(1, 1, 1); m.emissiveMap = tex; m.emissiveIntensity = 0.6;
    }
    m.update();
    return m;
  };
  const shape = (type: string, m: pc.StandardMaterial) => add(type, "render", { type, material: m });
  if (spec.kind === "tower") {
    const v = spec.values.length ? spec.values.slice(0, 5) : [1, 2, 4], max = Math.max(...v, 1);
    const bars = v.map((_, i) => shape("box", mat(spec.colors[i % 2])));
    shape("plane", mat("#15152c", 0.3)).setLocalScale(40, 1, 40);
    pDraw = (t) => {
      bars.forEach((b, i) => {
        const h = Math.max(0.05, (v[i] / max) * 7 * ease((t - i * 0.25) / 0.9));
        b.setLocalScale(1.1, h, 1.1); b.setLocalPosition((i - (v.length - 1) / 2) * 1.6, h / 2, 0);
      });
      cam.setLocalPosition(Math.sin(t * 0.25) * 4, 7, 17); cam.lookAt(0, 3, 0);
    };
  } else if (spec.kind === "crash") {
    // Cannon-es: a ball knocks a block tower down; simulated once, then replayed
    const world = new CANNON.World({ gravity: new CANNON.Vec3(0, -9.8, 0) });
    const floor = new CANNON.Body({ mass: 0, shape: new CANNON.Plane() });
    floor.quaternion.setFromEuler(-Math.PI / 2, 0, 0); world.addBody(floor);
    const bodies: CANNON.Body[] = [];
    for (let y = 0; y < 6; y++) for (let x = 0; x < 3; x++) bodies.push(new CANNON.Body({ mass: 1, shape: new CANNON.Box(new CANNON.Vec3(0.5, 0.5, 0.5)), position: new CANNON.Vec3((x - 1) * 1.02, 0.5 + y * 1.01, 0) }));
    const ball = new CANNON.Body({ mass: 12, shape: new CANNON.Sphere(0.9), position: new CANNON.Vec3(-9, 3, 0), velocity: new CANNON.Vec3(14, 4, 0) });
    bodies.push(ball); bodies.forEach((b) => world.addBody(b));
    const frames = Array.from({ length: 150 }, () => { world.step(1 / 60); world.step(1 / 60); return bodies.map((b) => [...b.position.toArray(), ...b.quaternion.toArray()]); });
    const parts = bodies.map((b, i) => shape(b === ball ? "sphere" : "box", mat(b === ball ? "#ffc83d" : spec.colors[i % 2])));
    parts[parts.length - 1].setLocalScale(1.8, 1.8, 1.8);
    shape("plane", mat("#15152c", 0.3)).setLocalScale(60, 1, 60);
    pDraw = (t) => {
      const now = frames[Math.max(0, Math.min(149, Math.floor(t * 30)))];
      parts.forEach((e, i) => { const [x, y, z, qx, qy, qz, qw] = now[i]; e.setLocalPosition(x, y, z); e.setLocalRotation(qx, qy, qz, qw); });
      cam.setLocalPosition(2, 6, 19); cam.lookAt(0, 3, 0);
    };
  } else if (spec.kind === "cube") {
    const box = shape("box", mat(spec.colors[0], 0.25, spec.logo));
    const moons = Array.from({ length: 24 }, (_, i) => shape("sphere", mat(spec.colors[1], 0.8)));
    pDraw = (t) => {
      box.setLocalScale(...([0, 1, 2].map(() => 3.2 * ease(t / 0.6)) as [number, number, number]));
      box.setLocalEulerAngles(Math.sin(t) * 12, t * 45, 0);
      moons.forEach((m, i) => { const a = (i / 24) * 6.283 + t * 0.8; m.setLocalScale(0.18, 0.18, 0.18); m.setLocalPosition(Math.cos(a) * 4, Math.sin(a * 2 + t) * 0.8, Math.sin(a) * 4); });
      cam.setLocalPosition(0, 3, 14); cam.lookAt(0, 0, 0);
    };
  } else {
    const coins = Array.from({ length: 90 }, (_, i) => shape("cylinder", mat(i % 5 ? "#ffc83d" : spec.colors[0], 0.25)));
    pDraw = (t) => {
      coins.forEach((c, i) => {
        c.setLocalScale(0.9, 0.14, 0.9);
        c.setLocalPosition((rnd(i) - 0.5) * 11, 9 - ((rnd(i + 1) * 18 + t * (4 + rnd(i + 2) * 4)) % 18), (rnd(i + 3) - 0.5) * 6);
        c.setLocalEulerAngles(t * 200 * rnd(i + 4), t * 90, 40 * rnd(i + 5));
      });
      cam.setLocalPosition(0, 0, 18); cam.lookAt(0, 0, 0);
    };
  }
}

(window as any).FX = {
  reset() { bKey = pKey = null; },
  // Babylon loads its shaders on first use and draws nothing until then: draw each effect once and wait
  ease: (name: string, p: number) => (gsap.parseEase(name) || gsap.parseEase("back.out"))(p),
  async warm(specs: Spec[]) {
    if (specs.some((s: any) => s.engine === "pixi")) await initPixi();
    for (const s of specs.filter((x: any) => x.engine === "babylon")) {
      (this as any).frame("babylon", s, 1);
      await new Promise((ok) => setTimeout(ok, 250));
      (this as any).frame("babylon", s, 1);
    }
  },
  frame(engine: string, spec: Spec, t: number): HTMLCanvasElement {
    if (engine === "babylon") {
      if (bKey !== spec) babylonScene((bKey = spec));
      bDraw!(t);
      return bCanvas;
    }
    if (engine === "ogl") return shader(spec.kind, spec.glsl || "", spec.colors, t);
    if (engine === "pixi") return (pixiFrame(spec.kind, spec.colors, t) || document.createElement("canvas"));
    if (pKey !== spec) playScene((pKey = spec));
    pDraw!(t);
    app!.root.syncHierarchy();
    app!.graphicsDevice.frameStart();
    app!.render();
    app!.graphicsDevice.frameEnd();
    return pCanvas;
  },
};
