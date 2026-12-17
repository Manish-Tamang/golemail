import { Logo } from "@/components/logo";

export default function Home() {
  return (
    <main style={{ maxWidth: 560, margin: "0 auto", padding: "96px 24px" }}>
      <Logo size={48} />
      <h1 style={{ fontSize: 28, fontWeight: 600, letterSpacing: "-0.025em", margin: "16px 0 0" }}>Golemail</h1>
      <p style={{ fontSize: 16, lineHeight: 1.6, color: "#64748b" }}>
        The server is running. Point the Android app at this URL and enter your access key.
      </p>
    </main>
  );
}
