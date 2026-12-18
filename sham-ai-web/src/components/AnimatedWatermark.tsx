interface AnimatedWatermarkProps {
  label?: string;
  visible?: boolean;
}

export function AnimatedWatermark({ label = 'SHOR AI', visible = true }: AnimatedWatermarkProps) {
  if (!visible) return null;
  return (
    <div className="sham-watermark" aria-hidden="true">
      <div className="sham-watermark-ring">
        <img src="/assets/sham-logo.jpg" alt="" className="sham-watermark-img" />
      </div>
      <span className="sham-watermark-text">{label || 'SHOR AI'}</span>
      <span className="sham-watermark-sheen" />
    </div>
  );
}
