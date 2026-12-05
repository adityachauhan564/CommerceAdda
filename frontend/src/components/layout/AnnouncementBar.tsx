import { Sparkles, X } from "lucide-react";
import { useState } from "react";
import { Link } from "react-router-dom";

interface AnnouncementBarProps {
  message?: string;
  ctaLabel?: string;
  ctaTo?: string;
  storageKey?: string;
}

export function AnnouncementBar({
  message = "Discover curated everyday gear from independent CommerceAdda sellers",
  ctaLabel = "Explore Catalog",
  ctaTo = "/products",
  storageKey = "commerceadda_announcement_v1_dismissed",
}: AnnouncementBarProps) {
  const [dismissed, setDismissed] = useState<boolean>(() => {
    if (typeof window === "undefined") {
      return false;
    }
    return window.sessionStorage.getItem(storageKey) === "1";
  });

  if (dismissed) {
    return null;
  }

  const handleDismiss = () => {
    setDismissed(true);
    window.sessionStorage.setItem(storageKey, "1");
  };

  return (
    <div className="border-b border-border bg-navy text-white dark:bg-elevated dark:text-foreground">
      <div className="mx-auto flex max-w-7xl items-center justify-between gap-3 px-4 py-2 text-xs sm:px-6">
        <div className="flex flex-1 flex-wrap items-center justify-center gap-2 text-center">
          <Sparkles className="h-3.5 w-3.5 text-promotion shrink-0" />
          <span className="font-medium">{message}</span>
          {ctaLabel && ctaTo && (
            <Link
              to={ctaTo}
              className="font-semibold text-promotion underline-offset-4 hover:underline"
            >
              {ctaLabel} →
            </Link>
          )}
        </div>
        <button
          type="button"
          onClick={handleDismiss}
          aria-label="Dismiss announcement"
          className="rounded p-1 opacity-75 transition-opacity hover:opacity-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  );
}
