import { cva, type VariantProps } from "class-variance-authority";
import { cn } from "@/lib/utils";

const styles = cva("inline-flex min-h-10 items-center justify-center gap-2 rounded-lg px-4 text-sm font-semibold transition-colors disabled:opacity-50", {
  variants: {
    variant: {
      default: "bg-primary text-white hover:bg-pitch",
      outline: "border border-line bg-white hover:bg-page",
      ghost: "px-2 text-primary hover:bg-page",
      danger: "border border-danger/40 bg-white text-danger hover:bg-danger/5",
    },
  },
  defaultVariants: { variant: "default" },
});
export function Button({ className, variant, ...props }: React.ComponentProps<"button"> & VariantProps<typeof styles>) {
  return <button type="button" className={cn(styles({ variant }), className)} {...props} />;
}
