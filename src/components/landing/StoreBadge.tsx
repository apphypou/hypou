import { cn } from "@/lib/utils";

const AppleLogo = ({ className }: { className?: string }) => (
  <svg viewBox="0 0 384 512" className={className} aria-hidden="true">
    <path
      fill="currentColor"
      d="M318.7 268.7c-.2-36.7 16.4-64.4 50-84.8-18.8-26.9-47.2-41.7-84.7-44.6-35.5-2.8-74.3 20.7-88.5 20.7-15 0-49.4-19.7-76.4-19.7C63.3 141.2 4 184.8 4 273.5q0 39.3 14.4 81.2c12.8 36.7 59 126.7 107.2 125.2 25.2-.6 43-17.9 75.8-17.9 31.8 0 48.3 17.9 76.4 17.9 48.6-.7 90.4-82.5 102.6-119.3-65.2-30.7-61.7-90-61.7-91.9zM260.6 110.8c25.6-30.4 23.3-58.1 22.6-68.1-22.7 1.3-49 15.4-64 32.8-16.5 18.6-26.2 41.6-24.1 67.6 24.5 1.9 46.9-10.7 65.5-32.3z"
    />
  </svg>
);

const GooglePlayLogo = ({ className }: { className?: string }) => (
  <svg viewBox="0 0 256 280" className={className} aria-hidden="true">
    <defs>
      <linearGradient id="gp-blue" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0" stopColor="#00C3FF" />
        <stop offset="1" stopColor="#1A73E8" />
      </linearGradient>
      <linearGradient id="gp-red" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stopColor="#FF3A44" />
        <stop offset="1" stopColor="#C31162" />
      </linearGradient>
      <linearGradient id="gp-yellow" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stopColor="#FFD400" />
        <stop offset="1" stopColor="#FF8A00" />
      </linearGradient>
      <linearGradient id="gp-green" x1="0" y1="1" x2="1" y2="0">
        <stop offset="0" stopColor="#00A95C" />
        <stop offset="1" stopColor="#00F076" />
      </linearGradient>
    </defs>
    {/* Blue left panel (play body) */}
    <path fill="url(#gp-blue)" d="M14 12c-3 1.6-5 4.7-5 9v238c0 4.3 2 7.4 5 9l132-128L14 12z" />
    {/* Green top-right panel */}
    <path fill="url(#gp-green)" d="M190 90L52 11C49.4 9.5 46.7 9.2 44.3 10.1L146 140l44-50z" />
    {/* Yellow right tip */}
    <path fill="url(#gp-yellow)" d="M232 122l-42-32-44 50 44 50 42-32c14-8 14-28 0-36z" />
    {/* Red bottom-right panel */}
    <path fill="url(#gp-red)" d="M44.3 269.9c2.4.9 5.1.6 7.7-.9l138-79-44-50L44.3 269.9z" />
  </svg>
);


interface StoreBadgeProps {
  store: "apple" | "google";
  href: string | null;
  highlighted?: boolean;
  className?: string;
}

const StoreBadge = ({ store, href, highlighted, className }: StoreBadgeProps) => {
  const isApple = store === "apple";
  const Icon = isApple ? AppleLogo : GooglePlayLogo;
  const comingSoon = !isApple && !href;
  const topLine = comingSoon ? "Google Play em breve" : isApple ? "Baixar na" : "Disponível no";
  const bottomLine = comingSoon ? "Avise-me" : isApple ? "App Store" : "Google Play";
  const ariaLabel = comingSoon ? "Avise-me quando o HYPOU chegar ao Android" : `Baixar HYPOU na ${bottomLine}`;

  return <a
    href={href || "/teste"}
    target={comingSoon ? undefined : "_blank"}
    rel={comingSoon ? undefined : "noopener noreferrer"}
    aria-label={ariaLabel}
    className={cn("store-badge", highlighted && "store-badge--highlighted", comingSoon && "store-badge--soon", className)}
  >
    <Icon className="store-badge__icon" />
    <span><span className="store-badge__label">{topLine}</span><span className="store-badge__name">{bottomLine}</span></span>
  </a>;
};

export default StoreBadge;
