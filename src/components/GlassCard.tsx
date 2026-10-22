import { type ReactNode } from "react";
import { cn } from "@/lib/utils";

interface GlassCardProps {
  children: ReactNode;
  hoverable?: boolean;
  className?: string;
  onClick?: () => void;
}

const GlassCard = ({ children, hoverable = false, className, onClick }: GlassCardProps) => {
  return (
    <div
      onClick={onClick}
      className={cn(
        "app-surface overflow-hidden transition-colors duration-200",
        hoverable && "hover:border-foreground/20 hover:bg-card/75",
        className
      )}
    >
      {children}
    </div>
  );
};

export default GlassCard;
