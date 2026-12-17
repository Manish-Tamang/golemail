import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "Golemail",
  description: "A self-hosted mail client: read Gmail, reply from your own domain.",
  robots: { index: false, follow: false },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body style={{ margin: 0, fontFamily: "system-ui, sans-serif", color: "#0f172a", background: "#fff" }}>
        {children}
      </body>
    </html>
  );
}
