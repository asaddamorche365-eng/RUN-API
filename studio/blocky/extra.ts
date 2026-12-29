// OGL (GLSL shaders) and PixiJS (2D effects). Every frame is a pure function of t.
import { Renderer, Program, Mesh, Triangle } from "ogl";
import "pixi.js/unsafe-eval"; // our CSP forbids eval
import { Application, Graphics } from "pixi.js";

const W = 540, H = 720;
const rnd = (i: number) => { const x = Math.sin(i * 127.1 + 311.7) * 43758.5453; return x - Math.floor(x); };
const HEAD = "precision highp float; uniform float t; uniform vec3 c1; uniform vec3 c2; varying vec2 vUv;\n";
const SHADERS: Record<string, string> = {
  plasma: "void main(){vec2 p=(vUv-.5)*vec2(3.,4.);float v=sin(p.x*2.+t)+sin(p.y*1.5-t*1.3)+sin(length(p)*3.-t*2.);gl_FragColor=vec4(mix(c1,c2,.5+.5*sin(v*2.))*(.25+.3*abs(v)),1.);}",
  tunnel: "void main(){vec2 p=(vUv-.5)*vec2(3.,4.);float r=length(p),a=atan(p.y,p.x);float s=step(.5,fract(1.2/r+t*1.5))*.6+.4*step(.7,fract(a*3.183+t*.3));gl_FragColor=vec4(mix(c1,c2,fract(1./r+t))*s*smoothstep(0.,.8,r),1.);}",
};

let gl: Renderer | null = null, made = "", mesh: Mesh | null = null, uniforms: any;
export function shader(kind: string, glsl: string, colors: string[], t: number): HTMLCanvasElement {
  if (!gl) { gl = new Renderer({ width: W, height: H, preserveDrawingBuffer: true }); }
  const c = gl.gl, key = kind + glsl + colors;
  if (made !== key) {
    made = key;
    const rgb = (h: string) => [1, 3, 5].map((i) => parseInt(h.substr(i, 2), 16) / 255);
    uniforms = { t: { value: 0 }, c1: { value: rgb(colors[0]) }, c2: { value: rgb(colors[1]) } };
    const vertex = "attribute vec2 uv; attribute vec2 position; varying vec2 vUv; void main(){vUv=uv;gl_Position=vec4(position,0.,1.);}";
    let body = SHADERS[kind] || SHADERS.plasma;
    if (kind === "custom" && glsl) {
      // a shader the model wrote is used only if it compiles
      const test = c.createShader(c.FRAGMENT_SHADER)!;
      c.shaderSource(test, HEAD + glsl); c.compileShader(test);
      if (c.getShaderParameter(test, c.COMPILE_STATUS)) body = glsl;
      c.deleteShader(test);
    }
    mesh = new Mesh(c, { geometry: new Triangle(c), program: new Program(c, { vertex, fragment: HEAD + body, uniforms }) });
  }
  uniforms.t.value = t;
  gl.render({ scene: mesh! });
  return c.canvas as HTMLCanvasElement;
}

let pixi: Application | null = null, ready: Promise<void> | null = null;
const g = new Graphics();
export function initPixi() {
  if (!ready) {
    const app = new Application();
    ready = app.init({ width: W, height: H, background: 0x000000, preference: "webgl", preserveDrawingBuffer: true, autoStart: false, antialias: true })
      .then(() => { app.stage.addChild(g); pixi = app; });
  }
  return ready;
}
export function pixiFrame(kind: string, colors: string[], t: number): HTMLCanvasElement | null {
  if (!pixi) return null;
  g.clear();
  if (kind === "confetti") {
    for (let i = 0; i < 160; i++) {
      const x = rnd(i) * W + Math.sin(t * 3 + i) * 20, y = ((rnd(i + 1) * 900 + t * (160 + rnd(i + 2) * 240)) % 900) - 90;
      g.rect(x, y, 10, 16 * Math.abs(Math.sin(t * 6 + i)) + 2).fill(i % 3 === 0 ? "#ffcc33" : colors[i % 2]);
    }
  } else if (kind === "shock") {
    for (let i = 0; i < 4; i++) {
      const p = (t * 1.2 + i / 4) % 1;
      g.circle(W / 2, H / 2, p * 500).stroke({ width: 26 * (1 - p) + 1, color: colors[i % 2], alpha: 1 - p });
    }
  } else {
    const step = Math.floor(t * 12);
    for (let i = 0; i < 90; i++) {
      const a = rnd(i + step * 97) * 6.283, r = 220 + rnd(i * 3 + step) * 140;
      g.poly([W / 2 + Math.cos(a) * r, H / 2 + Math.sin(a) * r, W / 2 + Math.cos(a - 0.012) * 640, H / 2 + Math.sin(a - 0.012) * 640, W / 2 + Math.cos(a + 0.012) * 640, H / 2 + Math.sin(a + 0.012) * 640]).fill({ color: 0xffffff, alpha: 0.8 });
    }
  }
  pixi.render();
  return pixi.canvas;
}
