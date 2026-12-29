// Fast mode is for rendering without a GPU (GitHub Actions): smaller shadow maps, no ambient occlusion,
// no multisampling, no supersampling and no motion blur. Set with "fast": true in the render props.
let on = false;
export const setFast = (v: boolean) => { on = v; };
export const fast = () => on;
