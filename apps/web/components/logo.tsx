const SHAPES = [
  { d: "M6 11L16 18.6L26 11V22H6Z", fill: "#fff" },
  { d: "M4 6H6V26H5A3 3 0 0 1 2 23V8A2 2 0 0 1 4 6Z", fill: "#4f7cff" },
  { d: "M28 6A2 2 0 0 1 30 8V23A3 3 0 0 1 27 26H26V6Z", fill: "#ff8a2a" },
  { d: "M6 22H16V26H6Z", fill: "#2fbf71" },
  { d: "M16 22H26V26H16Z", fill: "#ffc21a" },
  { d: "M6 6L16 13.6V18.6L6 11Z", fill: "#9b6bff" },
  { d: "M6 9L16 16.6V18.6L6 11Z", fill: "#8452f0" },
  { d: "M26 6V11L16 18.6V13.6Z", fill: "#ff4d5e" },
  { d: "M26 9V11L16 18.6V16.6Z", fill: "#e83a4b" },
];

export function Logo({ size = 32 }: { size?: number }) {
  return (
    <svg viewBox="0 0 32 32" width={size} height={size} aria-hidden>
      {SHAPES.map((shape) => (
        <path key={shape.d} d={shape.d} fill={shape.fill} />
      ))}
    </svg>
  );
}
