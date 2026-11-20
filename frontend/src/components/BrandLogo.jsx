import React from 'react';

/**
 * Professional Brand Logo for BISINDO AI
 * 
 * Design Concept: "The 3D Kinematic Gesture 'B'"
 * - High-fidelity AI-generated app mark:
 *   1. The letter 'B' rendered in sleek neon glass ribbon
 *   2. Fused with an expressive sign language hand silhouette
 *   3. Integrated kinematic computer vision landmark nodes
 *   4. Luminous electric violet, deep indigo, and cyan glow
 * 
 * Props:
 * - variant: 'dark' (for white/light backgrounds, e.g. white sections)
 *            'light' (for dark/wine backgrounds, e.g. Navbar & Footer)
 * - size: 'xs', 'sm', 'md', 'lg', 'xl'
 * - showWordmark: boolean (whether to render text "BISINDO AI")
 * - withBadge: boolean (whether to render the "AI" as a sleek pill badge)
 */
export default function BrandLogo({
  variant = 'light',
  size = 'md',
  showWordmark = true,
  withBadge = true,
  className = '',
}) {
  // Dimensions mapping
  const sizeMap = {
    xs: { box: 24, icon: 'w-6 h-6', text: 'text-sm', badge: 'text-[9px] px-1 py-0.2' },
    sm: { box: 28, icon: 'w-7 h-7', text: 'text-base', badge: 'text-[9px] px-1.5 py-0.5' },
    md: { box: 36, icon: 'w-9 h-9', text: 'text-lg', badge: 'text-[10px] px-1.5 py-0.5' },
    lg: { box: 48, icon: 'w-12 h-12', text: 'text-xl', badge: 'text-xs px-2 py-0.5' },
    xl: { box: 64, icon: 'w-16 h-16', text: 'text-2xl', badge: 'text-xs px-2.5 py-1' },
  };

  const currentSize = sizeMap[size] || sizeMap.md;

  // Color theming
  const isLight = variant === 'light';
  const textColor = isLight ? 'text-white' : 'text-[#292827]';

  return (
    <div className={`inline-flex items-center gap-2.5 select-none ${className}`}>
      {/* High-Fidelity 3D Glassmorphic Icon Mark */}
      <div className={`relative ${currentSize.icon} shrink-0 flex items-center justify-center`}>
        <img
          src="/images/bisindo-ai-logo.png"
          alt="Logo BISINDO AI"
          className="w-full h-full object-contain rounded-[9px] drop-shadow-md hover:scale-105 transition-transform duration-200"
        />
      </div>

      {/* Wordmark Typography */}
      {showWordmark && (
        <div className="flex items-center gap-2">
          <span
            className={`font-w700 tracking-[-0.02em] uppercase ${currentSize.text} ${textColor} font-sans leading-none`}
          >
            BISINDO
          </span>

          {withBadge ? (
            <span
              className={`inline-flex items-center justify-center font-w700 tracking-wider text-white uppercase rounded-[5px] bg-gradient-to-r from-[#7C3AED] via-[#6366F1] to-[#3B82F6] shadow-xs leading-none ${currentSize.badge}`}
            >
              AI
            </span>
          ) : (
            <span
              className={`font-w700 tracking-wider text-[#7C3AED] uppercase leading-none ${currentSize.text}`}
            >
              AI
            </span>
          )}
        </div>
      )}
    </div>
  );
}
