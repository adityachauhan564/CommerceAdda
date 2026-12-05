import { ShoppingBag } from "lucide-react";
import { useState } from "react";
import { resolveProductImageSrc } from "@/lib/media";
import { cn } from "@/lib/utils";

interface ProductImageProps {
  src?: string | null;
  alt: string;
  hint?: string;
  className?: string;
  imgClassName?: string;
  lazy?: boolean;
}

export function ProductImage({
  src,
  alt,
  hint,
  className,
  imgClassName,
  lazy = true,
}: ProductImageProps) {
  const [failed, setFailed] = useState(false);
  const resolved = !failed ? resolveProductImageSrc(src, hint ?? alt) : resolveProductImageSrc(null, hint ?? alt);

  if (!resolved) {
    return (
      <div className={cn("flex h-full w-full items-center justify-center bg-muted text-subtle", className)}>
        <ShoppingBag className="h-10 w-10 opacity-50" />
      </div>
    );
  }

  return (
    <img
      src={resolved}
      alt={alt}
      loading={lazy ? "lazy" : "eager"}
      onError={() => setFailed(true)}
      className={cn("h-full w-full object-cover", imgClassName)}
    />
  );
}
