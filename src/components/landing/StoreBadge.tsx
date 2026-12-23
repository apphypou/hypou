import { useId } from "react";
import { cn } from "@/lib/utils";

const GooglePlayLogo = ({ className }: { className?: string }) => {
  const id = useId();
  return (
    <svg viewBox="0 0 256 280" className={className} aria-hidden="true">
      <defs>
        <linearGradient id={`${id}-gp-blue`} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#00C3FF" />
          <stop offset="1" stopColor="#1A73E8" />
        </linearGradient>
        <linearGradient id={`${id}-gp-red`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#FF3A44" />
          <stop offset="1" stopColor="#C31162" />
        </linearGradient>
        <linearGradient id={`${id}-gp-yellow`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#FFD400" />
          <stop offset="1" stopColor="#FF8A00" />
        </linearGradient>
        <linearGradient id={`${id}-gp-green`} x1="0" y1="1" x2="1" y2="0">
          <stop offset="0" stopColor="#00A95C" />
          <stop offset="1" stopColor="#00F076" />
        </linearGradient>
      </defs>
      {/* Blue left panel (play body) */}
      <path fill={`url(#${id}-gp-blue)`} d="M14 12c-3 1.6-5 4.7-5 9v238c0 4.3 2 7.4 5 9l132-128L14 12z" />
      {/* Green top-right panel */}
      <path fill={`url(#${id}-gp-green)`} d="M190 90L52 11C49.4 9.5 46.7 9.2 44.3 10.1L146 140l44-50z" />
      {/* Yellow right tip */}
      <path fill={`url(#${id}-gp-yellow)`} d="M232 122l-42-32-44 50 44 50 42-32c14-8 14-28 0-36z" />
      {/* Red bottom-right panel */}
      <path fill={`url(#${id}-gp-red)`} d="M44.3 269.9c2.4.9 5.1.6 7.7-.9l138-79-44-50L44.3 269.9z" />
    </svg>
  );
};

interface StoreBadgeProps {
  store: "apple" | "google";
  href: string;
  highlighted?: boolean;
  className?: string;
}

const StoreBadge = ({ store, href, highlighted, className }: StoreBadgeProps) => {
  const isApple = store === "apple";
  const ariaLabel = isApple ? "Baixar HYPOU na App Store" : "Baixar HYPOU no Google Play";

  return <a
    href={href}
    target="_blank"
    rel="noopener noreferrer"
    aria-label={ariaLabel}
    className={cn("store-badge", isApple && "store-badge--apple", highlighted && "store-badge--highlighted", className)}
  >
    {isApple ? <img className="store-badge__artwork" src="/marketing/app-store-pt-br.svg" alt="" width="180" height="60" /> : <>
      <GooglePlayLogo className="store-badge__icon" />
      <span><span className="store-badge__label">Disponível no</span><span className="store-badge__name">Google Play</span></span>
    </>}
  </a>;
};

export default StoreBadge;
