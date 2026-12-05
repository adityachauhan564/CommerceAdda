const LOCAL_ASSET_BY_FILENAME: Record<string, string> = {
  "anc-headphones-front.jpg": "/images/prod-headphones.jpg",
  "mech-keyboard-top.jpg": "/images/prod-keyboard.jpg",
  "electric-kettle.jpg": "/images/prod-kettle.jpg",
  "commuter-backpack.jpg": "/images/prod-backpack.jpg",
};

const FALLBACK_BY_KEYWORD: { match: RegExp; src: string }[] = [
  { match: /headphone|audio|earbud|speaker/i, src: "/images/prod-headphones.jpg" },
  { match: /keyboard|mech|key/i, src: "/images/prod-keyboard.jpg" },
  { match: /kettle|kitchen|home|coffee/i, src: "/images/prod-kettle.jpg" },
  { match: /backpack|bag|apparel|laptop/i, src: "/images/prod-backpack.jpg" },
];

export const HERO_IMAGE_SRC = "/images/hero-showcase.jpg";

export function resolveProductImageSrc(url?: string | null, hint?: string): string | null {
  if (url) {
    const trimmed = url.trim();
    if (trimmed.includes("cdn.commerceadda.dev")) {
      const filename = trimmed.split("/").pop()?.toLowerCase() ?? "";
      if (LOCAL_ASSET_BY_FILENAME[filename]) {
        return LOCAL_ASSET_BY_FILENAME[filename];
      }
    } else if (trimmed.length > 0) {
      return trimmed;
    }
  }
  if (hint) {
    for (const entry of FALLBACK_BY_KEYWORD) {
      if (entry.match.test(hint)) {
        return entry.src;
      }
    }
  }
  return null;
}
