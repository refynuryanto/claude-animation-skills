import type { Metadata } from "next";
import localFont from "next/font/local";
import "./globals.css";

const brand = localFont({ src: "./brand.ttf", variable: "--font-brand" });
export const metadata: Metadata = { title: "SLW Skor Admin", robots: { index: false, follow: false } };

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return <html lang="id" className={brand.variable}><body>{children}</body></html>;
}
