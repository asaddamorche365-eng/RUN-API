// Promo layer over the 3D film: a hook at the start, the product screenshot on chosen scenes, an end card.
import React from "react";
import { AbsoluteFill, Img, interpolate, spring, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { useCaptionFont } from "./Captions";

export type PromoProps = { hook?: string; hookFrames?: number; screenshot?: string; screens?: [number, number][]; endFrom?: number; endTitle?: string; endLine?: string };

export const Promo: React.FC<PromoProps> = ({ hook, hookFrames = 75, screenshot, screens = [], endFrom, endTitle, endLine }) => {
  const frame = useCurrentFrame();
  const { fps, width, height } = useVideoConfig();
  const ready = useCaptionFont();
  if (!ready) return null;
  const k = height / 960;
  const pop = (from: number) => spring({ frame: frame - from, fps, config: { damping: 14 } });
  const font: React.CSSProperties = { fontFamily: "CaptionFont", fontWeight: 700, textAlign: "center", color: "#fff" };
  const end = endFrom !== undefined && frame >= endFrom;
  const screen = screens.find(([a, b]) => frame >= a && frame < b);
  return (
    <AbsoluteFill>
      {hook && frame < hookFrames ? (
        <div style={{ ...font, position: "absolute", top: 60 * k, left: 40 * k, width: width - 80 * k, fontSize: 54 * k, lineHeight: 1.2,
          padding: `${14 * k}px 0`, background: "#7c5cff", borderRadius: 24 * k, transform: `scale(${pop(0)})` }}>{hook}</div>
      ) : null}
      {screenshot && screen && !end ? (
        <div style={{ position: "absolute", top: 40 * k, height: 590 * k, width, display: "flex", justifyContent: "center", transform: `translateY(${interpolate(pop(screen[0]), [0, 1], [height, 0])}px)` }}>
          <Img src={staticFile(screenshot)} style={{ maxHeight: "100%", maxWidth: width * 0.82, objectFit: "contain", border: `${8 * k}px solid #101014`, borderRadius: 30 * k }} />
        </div>
      ) : null}
      {end ? (
        <AbsoluteFill style={{ background: "rgba(8,8,12,0.88)", justifyContent: "center", alignItems: "center", padding: 40 * k }}>
          <div style={{ ...font, fontSize: 72 * k, lineHeight: 1.15, transform: `scale(${pop(endFrom!)})` }}>{endTitle}</div>
          {endLine ? <div style={{ ...font, marginTop: 28 * k, fontSize: 34 * k, padding: `${14 * k}px ${30 * k}px`, background: "#7c5cff", borderRadius: 40 * k, transform: `scale(${pop(endFrom! + 8)})` }}>{endLine}</div> : null}
        </AbsoluteFill>
      ) : null}
    </AbsoluteFill>
  );
};
