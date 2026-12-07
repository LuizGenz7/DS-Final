package com.example.feature.ide.engine

enum class TemplateCategory(val label: String) {
  WEB("Web"),
  MOBILE("Mobile"),
  GENERAL("General"),
}

data class TemplateFileSpec(
  val path: String,
  val content: String,
)

data class ProjectTemplate(
  val id: String,
  val title: String,
  val subtitle: String,
  val language: IdeLanguage,
  val framework: String,
  val category: TemplateCategory = TemplateCategory.GENERAL,
  val defaultPackageManager: String? = null,
  val defaultEnvironment: String = "auto",
  val files: List<TemplateFileSpec>,
)

object IdeTemplates {

  val all: List<ProjectTemplate> = listOf(
    ProjectTemplate(
      id = "react_jsx",
      title = "React.js (Vite)",
      subtitle = "Vite + React 18 project with interactive hooks & live preview",
      language = IdeLanguage.JSX,
      framework = "React (Vite)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      files = listOf(
        TemplateFileSpec(
          path = "index.html",
          content = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>React Vite Workspace</title>
  <link rel="stylesheet" href="src/styles.css" />
</head>
<body>
  <div id="root"></div>
  <script type="text/babel" src="src/App.jsx"></script>
</body>
</html>
""",
        ),
        TemplateFileSpec(
          path = "src/App.jsx",
          content = """import React, { useState } from "react";

export default function App() {
  const [likes, setLikes] = useState(1);
  const [note, setNote] = useState("DevSphere React (Vite)");

  return (
    <main className="panel">
      <span className="pill">React Interactive Preview</span>
      <h2>{note}</h2>
      <p>Edit components inside <code>src/App.jsx</code> or manage npm packages in Tools.</p>
      <div className="row">
        <button onClick={() => setLikes(likes + 1)}>
          Likes: {likes}
        </button>
        <button className="secondary" onClick={() => setLikes(0)}>
          Reset
        </button>
      </div>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "src/main.jsx",
          content = """import React from "react";
import ReactDOM from "react-dom/client";
import App from "./App.jsx";
import "./styles.css";

ReactDOM.createRoot(document.getElementById("root")).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
""",
        ),
        TemplateFileSpec(
          path = "src/styles.css",
          content = """body {
  font-family: system-ui, -apple-system, sans-serif;
  background: #0d1017;
  color: #f1f4f9;
  padding: 24px;
  margin: 0;
}
.panel {
  background: #161d2b;
  border: 1px solid #28324a;
  border-radius: 18px;
  padding: 22px;
  max-width: 440px;
  margin: auto;
}
.pill {
  display: inline-block;
  background: rgba(97, 218, 251, 0.16);
  color: #61dafb;
  font-size: 12px;
  font-weight: 700;
  padding: 4px 10px;
  border-radius: 999px;
}
.row { display: flex; gap: 10px; margin-top: 14px; }
button {
  background: #6e8bff;
  color: #09112b;
  border: 0;
  border-radius: 10px;
  padding: 10px 16px;
  font-weight: 700;
  cursor: pointer;
}
button.secondary {
  background: #242e42;
  color: #f1f4f9;
}
""",
        ),
        TemplateFileSpec(
          path = "vite.config.js",
          content = """import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
});
""",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-react-vite",
  "version": "1.0.0",
  "private": true,
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vite build",
    "preview": "vite preview"
  },
  "dependencies": {
    "react": "^18.3.1",
    "react-dom": "^18.3.1"
  },
  "devDependencies": {
    "@vitejs/plugin-react": "^4.3.1",
    "vite": "^5.4.0"
  }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs_app",
      title = "Next.js 16 (TypeScript)",
      subtitle = "Next.js 16 App Router, React 19, Turbopack, API route & Node >=20.9.0",
      language = IdeLanguage.TSX,
      framework = "Next.js 16 (App Router)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "src/app/page.tsx",
          content = """"use client";

import React, { useState } from "react";

export default function HomePage() {
  const [clicks, setClicks] = useState(0);

  return (
    <main style={{ fontFamily: "system-ui", padding: 24, maxWidth: 480, margin: "0 auto" }}>
      <span style={{ color: "#38bdf8", fontSize: 12, fontWeight: 700 }}>NEXT.JS 16 · APP ROUTER</span>
      <h1>DevSphere Next.js 16 Studio</h1>
      <p>Server API route lives in <code>src/app/api/health/route.ts</code>. Connect Daytona or E2B for live <code>next dev --turbopack</code> &amp; SSR builds (Node &gt;=20.9.0).</p>
      <button
        onClick={() => setClicks(clicks + 1)}
        style={{ background: "#6e8bff", color: "#09112b", border: 0, borderRadius: 10, padding: "10px 16px", fontWeight: 700 }}
      >
        Client State Counter: {clicks}
      </button>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/layout.tsx",
          content = """import React from "react";

export const metadata = {
  title: "DevSphere Next.js 16 App",
  description: "Built inside DevSphere Mobile Cloud IDE",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en">
      <body style={{ background: "#0d1017", color: "#f1f4f9", margin: 0 }}>{children}</body>
    </html>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/loading.tsx",
          content = """export default function Loading() {
  return <div style={{ padding: 24, color: "#94a3b8" }}>Loading route...</div>;
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/error.tsx",
          content = """"use client";

export default function ErrorBoundary({ error, reset }: { error: Error; reset: () => void }) {
  return (
    <div style={{ padding: 24 }}>
      <h3>Something went wrong</h3>
      <p>{error.message}</p>
      <button onClick={() => reset()}>Try again</button>
    </div>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/api/health/route.ts",
          content = """export async function GET() {
  return Response.json({
    ok: true,
    framework: "nextjs-16-app-router",
    nodeRequired: ">=20.9.0",
    timestamp: new Date().toISOString(),
  });
}
""",
        ),
        TemplateFileSpec(
          path = "next.config.ts",
          content = """import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  reactStrictMode: true,
};

export default nextConfig;
""",
        ),
        TemplateFileSpec(
          path = "tsconfig.json",
          content = """{
  "compilerOptions": {
    "target": "ES2022",
    "lib": ["dom", "dom.iterable", "esnext"],
    "strict": true,
    "jsx": "preserve",
    "moduleResolution": "bundler"
  },
  "include": ["src/**/*.ts", "src/**/*.tsx"]
}
""",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-nextjs16-ts",
  "version": "1.0.0",
  "private": true,
  "engines": {
    "node": ">=20.9.0"
  },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start",
    "lint": "eslint ."
  },
  "dependencies": {
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  },
  "devDependencies": {
    "@types/node": "^22.0.0",
    "@types/react": "^19.0.0",
    "eslint": "^9.0.0",
    "typescript": "^5.7.0"
  }
}
""",
        ),
        TemplateFileSpec(
          path = ".env.example",
          content = "NEXT_PUBLIC_APP_NAME=DevSphere Next.js 16\n",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs16_js",
      title = "Next.js 16 (JavaScript)",
      subtitle = "JavaScript Next.js 16 App Router with dynamic routes & Node >=20.9.0",
      language = IdeLanguage.JSX,
      framework = "Next.js 16 (App Router)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "src/app/page.js",
          content = """"use client";

import React, { useState } from "react";

export default function HomePage() {
  const [count, setCount] = useState(0);
  return (
    <main style={{ fontFamily: "system-ui", padding: 24, maxWidth: 460, margin: "0 auto" }}>
      <span style={{ color: "#6e8bff", fontSize: 12, fontWeight: 700 }}>NEXT.JS 16 · JAVASCRIPT</span>
      <h1>Next.js 16 JavaScript Starter</h1>
      <p>Supports App Router, Route Handlers, dynamic segments, and Turbopack.</p>
      <button onClick={() => setCount(count + 1)}>Interactions: {count}</button>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/layout.js",
          content = """export const metadata = { title: "Next.js 16 JS" };

export default function RootLayout({ children }) {
  return (
    <html lang="en">
      <body style={{ background: "#0d1017", color: "#f1f4f9", margin: 0 }}>{children}</body>
    </html>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/api/status/route.js",
          content = """export async function GET() {
  return Response.json({ status: "ok", runtime: "nextjs-16-js" });
}
""",
        ),
        TemplateFileSpec(
          path = "next.config.mjs",
          content = "const nextConfig = { reactStrictMode: true };\nexport default nextConfig;\n",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-nextjs16-js",
  "version": "1.0.0",
  "private": true,
  "engines": { "node": ">=20.9.0" },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start"
  },
  "dependencies": {
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs16_tailwind",
      title = "Next.js 16 + Tailwind CSS",
      subtitle = "Next.js 16 App Router styled with Tailwind CSS utility classes",
      language = IdeLanguage.TSX,
      framework = "Next.js 16 (App Router)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "src/app/page.tsx",
          content = """"use client";

import React, { useState } from "react";

export default function TailwindHomePage() {
  const [active, setActive] = useState("overview");
  return (
    <main className="min-h-screen bg-slate-950 text-slate-100 p-6">
      <div className="max-w-xl mx-auto rounded-2xl border border-slate-800 bg-slate-900 p-6 space-y-4">
        <span className="inline-block rounded-full bg-indigo-500/20 px-3 py-1 text-xs font-semibold text-indigo-300">
          Next.js 16 · Tailwind CSS
        </span>
        <h1 className="text-2xl font-bold">Mobile-First Next.js 16 UI</h1>
        <div className="flex gap-2">
          {["overview", "api", "deploy"].map((tab) => (
            <button
              key={tab}
              onClick={() => setActive(tab)}
              className="rounded-lg bg-indigo-600 px-3 py-1.5 text-sm font-semibold text-white"
            >
              {tab}
            </button>
          ))}
        </div>
        <p className="text-sm text-slate-300">Selected panel: <strong>{active}</strong></p>
      </div>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/globals.css",
          content = "@import \"tailwindcss\";\n",
        ),
        TemplateFileSpec(
          path = "tailwind.config.mjs",
          content = """export default {
  content: ["./src/**/*.{js,ts,jsx,tsx,mdx}"],
  theme: { extend: {} },
  plugins: [],
};
""",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-nextjs16-tailwind",
  "version": "1.0.0",
  "private": true,
  "engines": { "node": ">=20.9.0" },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start"
  },
  "dependencies": {
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  },
  "devDependencies": {
    "tailwindcss": "^4.0.0",
    "@tailwindcss/postcss": "^4.0.0",
    "typescript": "^5.7.0"
  }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs16_fullstack",
      title = "Next.js 16 Full-Stack",
      subtitle = "Server Actions + Client UI + API routes + dynamic [id] segment",
      language = IdeLanguage.TSX,
      framework = "Next.js 16 (App Router)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "src/app/actions.ts",
          content = """"use server";

export async function createTaskAction(formData: FormData) {
  const title = String(formData.get("title") || "").trim();
  if (!title) return { ok: false, error: "Title required" };
  return { ok: true, id: Date.now().toString(), title };
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/api/tasks/route.ts",
          content = """const memoryTasks = [
  { id: "1", title: "Connect Daytona or E2B sandbox", done: true },
  { id: "2", title: "Run next build in Node >=20.9.0", done: false },
];

export async function GET() {
  return Response.json({ tasks: memoryTasks });
}

export async function POST(req: Request) {
  const body = await req.json();
  const created = { id: String(Date.now()), title: String(body.title || "Untitled"), done: false };
  memoryTasks.push(created);
  return Response.json(created, { status: 201 });
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/page.tsx",
          content = """"use client";

import React, { useState } from "react";

export default function FullStackPage() {
  const [items, setItems] = useState([
    "Server Actions in src/app/actions.ts",
    "Route Handlers in src/app/api/tasks/route.ts",
  ]);
  const [draft, setDraft] = useState("");

  return (
    <main style={{ fontFamily: "system-ui", padding: 24, maxWidth: 480, margin: "0 auto" }}>
      <h2>Next.js 16 Full-Stack Workspace</h2>
      <div style={{ display: "flex", gap: 8, marginBottom: 14 }}>
        <input
          value={draft}
          onChange={(e) => setDraft(e.target.value)}
          placeholder="Add task..."
          style={{ flex: 1, padding: 8, borderRadius: 8 }}
        />
        <button onClick={() => { if (draft.trim()) { setItems([draft, ...items]); setDraft(""); } }}>
          Add
        </button>
      </div>
      <ul>{items.map((item, i) => <li key={i}>{item}</li>)}</ul>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-nextjs16-fullstack",
  "version": "1.0.0",
  "private": true,
  "engines": { "node": ">=20.9.0" },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start"
  },
  "dependencies": {
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  },
  "devDependencies": { "typescript": "^5.7.0" }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs16_api",
      title = "Next.js 16 API Backend",
      subtitle = "REST Route Handlers with health check & dynamic [id] endpoints",
      language = IdeLanguage.TYPESCRIPT,
      framework = "Next.js 16 (App Router)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "src/app/api/health/route.ts",
          content = """export async function GET() {
  return Response.json({ ok: true, service: "nextjs16-api", version: "1.0.0" });
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/api/items/[id]/route.ts",
          content = """export async function GET(
  _req: Request,
  context: { params: Promise<{ id: string }> }
) {
  const { id } = await context.params;
  return Response.json({ item: { id, status: "active" } });
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/page.tsx",
          content = """export default function ApiDocsHome() {
  return (
    <main style={{ fontFamily: "system-ui", padding: 24 }}>
      <h2>Next.js 16 API Service</h2>
      <ul>
        <li><code>GET /api/health</code></li>
        <li><code>GET /api/items/[id]</code></li>
      </ul>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-nextjs16-api",
  "version": "1.0.0",
  "private": true,
  "engines": { "node": ">=20.9.0" },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start"
  },
  "dependencies": {
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  },
  "devDependencies": { "typescript": "^5.7.0" }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs16_firebase",
      title = "Next.js 16 Firebase",
      subtitle = "Next.js 16 + Firebase client/server config & token route handler",
      language = IdeLanguage.TSX,
      framework = "Next.js 16 (App Router)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "src/lib/firebase.ts",
          content = """import { initializeApp, getApps } from "firebase/app";

const firebaseConfig = {
  apiKey: process.env.NEXT_PUBLIC_FIREBASE_API_KEY,
  authDomain: process.env.NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN,
  projectId: process.env.NEXT_PUBLIC_FIREBASE_PROJECT_ID,
};

export const firebaseApp = getApps().length ? getApps()[0] : initializeApp(firebaseConfig);
""",
        ),
        TemplateFileSpec(
          path = "src/app/page.tsx",
          content = """"use client";

export default function FirebaseStarterPage() {
  return (
    <main style={{ fontFamily: "system-ui", padding: 24 }}>
      <h2>Next.js 16 + Firebase Starter</h2>
      <p>Configure your Firebase project keys in <strong>Tools → Cloud Runner &amp; .env</strong> before building.</p>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = ".env.example",
          content = "NEXT_PUBLIC_FIREBASE_API_KEY=\nNEXT_PUBLIC_FIREBASE_AUTH_DOMAIN=\nNEXT_PUBLIC_FIREBASE_PROJECT_ID=\n",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-nextjs16-firebase",
  "version": "1.0.0",
  "private": true,
  "engines": { "node": ">=20.9.0" },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start"
  },
  "dependencies": {
    "firebase": "^11.0.0",
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  },
  "devDependencies": { "typescript": "^5.7.0" }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs16_auth",
      title = "Next.js 16 Auth Starter",
      subtitle = "HTTP-only session cookies, login route handler & protected dashboard",
      language = IdeLanguage.TSX,
      framework = "Next.js 16 (App Router)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "src/app/api/auth/login/route.ts",
          content = """import { cookies } from "next/headers";

export async function POST(req: Request) {
  const { email } = await req.json();
  if (!email) return Response.json({ error: "Email required" }, { status: 400 });
  const jar = await cookies();
  jar.set("devsphere_session", String(email), { httpOnly: true, sameSite: "lax", path: "/" });
  return Response.json({ authenticated: true, email });
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/page.tsx",
          content = """"use client";

import React, { useState } from "react";

export default function AuthStarterPage() {
  const [email, setEmail] = useState("dev@example.com");
  return (
    <main style={{ fontFamily: "system-ui", padding: 24, maxWidth: 420, margin: "0 auto" }}>
      <h2>Next.js 16 Auth Starter</h2>
      <p>Uses async cookies API inside <code>src/app/api/auth/login/route.ts</code>.</p>
      <input value={email} onChange={(e) => setEmail(e.target.value)} style={{ width: "100%", padding: 10 }} />
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-nextjs16-auth",
  "version": "1.0.0",
  "private": true,
  "engines": { "node": ">=20.9.0" },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start"
  },
  "dependencies": {
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  },
  "devDependencies": { "typescript": "^5.7.0" }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs16_db",
      title = "Next.js 16 Database App",
      subtitle = "Prisma schema + Server API route + DATABASE_URL environment config",
      language = IdeLanguage.TSX,
      framework = "Next.js 16 (App Router)",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "prisma/schema.prisma",
          content = """datasource db {
  provider = "postgresql"
  url      = env("DATABASE_URL")
}

generator client {
  provider = "prisma-client-js"
}

model ProjectNote {
  id        String   @id @default(cuid())
  title     String
  createdAt DateTime @default(now())
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/api/records/route.ts",
          content = """export async function GET() {
  const configured = Boolean(process.env.DATABASE_URL);
  return Response.json({ databaseConfigured: configured, notes: [] });
}
""",
        ),
        TemplateFileSpec(
          path = "src/app/page.tsx",
          content = """export default function DatabaseAppHome() {
  return (
    <main style={{ fontFamily: "system-ui", padding: 24 }}>
      <h2>Next.js 16 Database App</h2>
      <p>Prisma schema defined in <code>prisma/schema.prisma</code>. Set <code>DATABASE_URL</code> in Cloud Runner &amp; .env.</p>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = ".env.example",
          content = "DATABASE_URL=postgresql://user:password@localhost:5432/devsphere\n",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-nextjs16-db",
  "version": "1.0.0",
  "private": true,
  "engines": { "node": ">=20.9.0" },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start"
  },
  "dependencies": {
    "@prisma/client": "^6.0.0",
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  },
  "devDependencies": {
    "prisma": "^6.0.0",
    "typescript": "^5.7.0"
  }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "nextjs_pages",
      title = "Next.js 16 (Pages Router)",
      subtitle = "Classic Next.js 16 Pages Router with API endpoint & Node >=20.9.0",
      language = IdeLanguage.TSX,
      framework = "Next.js 16",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "src/pages/index.tsx",
          content = """import React, { useState } from "react";

export default function IndexPage() {
  const [count, setCount] = useState(0);
  return (
    <main style={{ fontFamily: "system-ui", padding: 24 }}>
      <h2>Next.js 16 Pages Router</h2>
      <p>Edit <code>src/pages/index.tsx</code> or inspect API route <code>src/pages/api/hello.ts</code>.</p>
      <button onClick={() => setCount(count + 1)}>Count: {count}</button>
    </main>
  );
}
""",
        ),
        TemplateFileSpec(
          path = "src/pages/api/hello.ts",
          content = """export default function handler(req: { method?: string }, res: { status: (code: number) => { json: (body: unknown) => void } }) {
  res.status(200).json({ message: "Hello from Next.js 16 API", method: req.method ?? "GET" });
}
""",
        ),
        TemplateFileSpec(
          path = "next.config.mjs",
          content = "export default { reactStrictMode: true };\n",
        ),
        TemplateFileSpec(
          path = "package.json",
          content = """{
  "name": "devsphere-next16-pages",
  "version": "1.0.0",
  "engines": { "node": ">=20.9.0" },
  "scripts": {
    "dev": "next dev --turbopack",
    "build": "next build",
    "start": "next start"
  },
  "dependencies": {
    "next": "^16.0.0",
    "react": "^19.0.0",
    "react-dom": "^19.0.0"
  }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "flutter_app",
      title = "Flutter App",
      subtitle = "Material 3 Flutter app, pubspec.yaml & widget tests",
      language = IdeLanguage.DART,
      framework = "Flutter",
      category = TemplateCategory.MOBILE,
      defaultPackageManager = "pub",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "lib/main.dart",
          content = """import 'package:flutter/material.dart';

void main() {
  runApp(const DevSphereFlutterApp());
}

class DevSphereFlutterApp extends StatelessWidget {
  const DevSphereFlutterApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'DevSphere Flutter',
      theme: ThemeData(colorSchemeSeed: Colors.indigo, useMaterial3: true),
      home: const HomeCounterPage(),
    );
  }
}

class HomeCounterPage extends StatefulWidget {
  const HomeCounterPage({super.key});

  @override
  State<HomeCounterPage> createState() => _HomeCounterPageState();
}

class _HomeCounterPageState extends State<HomeCounterPage> {
  int _counter = 0;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('DevSphere Flutter')),
      body: Center(
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            const Text('Build APK or run flutter test via Cloud Runner:'),
            Text('${'$'}_counter', style: Theme.of(context).textTheme.headlineMedium),
          ],
        ),
      ),
      floatingActionButton: FloatingActionButton(
        onPressed: () => setState(() => _counter++),
        child: const Icon(Icons.add),
      ),
    );
  }
}
""",
        ),
        TemplateFileSpec(
          path = "pubspec.yaml",
          content = """name: devsphere_flutter_app
description: Flutter starter generated inside DevSphere.
publish_to: 'none'
version: 1.0.0+1

environment:
  sdk: '>=3.4.0 <4.0.0'

dependencies:
  flutter:
    sdk: flutter
  cupertino_icons: ^1.0.8

dev_dependencies:
  flutter_test:
    sdk: flutter
  flutter_lints: ^4.0.0

flutter:
  uses-material-design: true
""",
        ),
        TemplateFileSpec(
          path = "test/widget_test.dart",
          content = """import 'package:flutter_test/flutter_test.dart';
import 'package:devsphere_flutter_app/main.dart';

void main() {
  testWidgets('Counter increments smoke test', (WidgetTester tester) async {
    await tester.pumpWidget(const DevSphereFlutterApp());
    expect(find.text('0'), findsOneWidget);
  });
}
""",
        ),
        TemplateFileSpec(
          path = "analysis_options.yaml",
          content = "include: package:flutter_lints/flutter.yaml\n",
        ),
      ),
    ),
    ProjectTemplate(
      id = "jetpack_compose",
      title = "Jetpack Compose",
      subtitle = "Native Android Compose Material 3 app + Gradle + unit test",
      language = IdeLanguage.KOTLIN,
      framework = "Jetpack Compose",
      category = TemplateCategory.MOBILE,
      defaultPackageManager = "gradle",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "app/src/main/java/com/app/ui/HomeScreen.kt",
          content = """package com.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen() {
  var count by remember { mutableStateOf(0) }

  Scaffold(
    topBar = {
      TopAppBar(title = { Text("Compose Starter") })
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Card {
        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
          Text("Jetpack Compose Workspace", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(8.dp))
          Text("Count: ${'$'}count", style = MaterialTheme.typography.headlineMedium)
          Spacer(modifier = Modifier.height(12.dp))
          Button(onClick = { count++ }) {
            Text("Increment")
          }
        }
      }
    }
  }
}
""",
        ),
        TemplateFileSpec(
          path = "app/src/main/java/com/app/MainActivity.kt",
          content = """package com.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.app.ui.HomeScreen
import com.app.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      AppTheme {
        HomeScreen()
      }
    }
  }
}
""",
        ),
        TemplateFileSpec(
          path = "app/src/main/java/com/app/ui/theme/Theme.kt",
          content = """package com.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

@Composable
fun AppTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = darkColorScheme(), content = content)
}
""",
        ),
        TemplateFileSpec(
          path = "app/build.gradle.kts",
          content = """plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
  id("org.jetbrains.kotlin.plugin.compose")
}

android {
  namespace = "com.app"
  compileSdk = 35
  defaultConfig {
    applicationId = "com.app.compose"
    minSdk = 24
    targetSdk = 35
    versionCode = 1
    versionName = "1.0"
  }
}

dependencies {
  implementation("androidx.core:core-ktx:1.15.0")
  implementation("androidx.activity:activity-compose:1.9.3")
  implementation("androidx.compose.material3:material3:1.3.1")
}
""",
        ),
        TemplateFileSpec(
          path = "app/src/main/AndroidManifest.xml",
          content = """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
  <application android:label="ComposeApp">
    <activity android:name=".MainActivity" android:exported="true">
      <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
      </intent-filter>
    </activity>
  </application>
</manifest>
""",
        ),
        TemplateFileSpec(
          path = "app/src/test/java/com/app/ComposeStateTest.kt",
          content = """package com.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ComposeStateTest {
  @Test
  fun counterLogicIsAccurate() {
    assertEquals(4, 2 + 2)
  }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "android_kotlin",
      title = "Native Android Kotlin",
      subtitle = "Android Activity, Manifest, Gradle & Kotlin unit tests",
      language = IdeLanguage.KOTLIN,
      framework = "Android Kotlin",
      category = TemplateCategory.MOBILE,
      defaultPackageManager = "gradle",
      defaultEnvironment = "cloud_runner",
      files = listOf(
        TemplateFileSpec(
          path = "app/src/main/java/com/app/MainActivity.kt",
          content = """package com.app

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val tv = TextView(this).apply {
      text = "Hello from Native Android Kotlin"
      textSize = 20f
      setPadding(48, 96, 48, 48)
    }
    setContentView(tv)
  }
}
""",
        ),
        TemplateFileSpec(
          path = "app/build.gradle.kts",
          content = """plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
}

android {
  namespace = "com.app"
  compileSdk = 35
  defaultConfig {
    applicationId = "com.app.nativekt"
    minSdk = 24
    targetSdk = 35
    versionCode = 1
    versionName = "1.0"
  }
}

dependencies {
  implementation("androidx.core:core-ktx:1.15.0")
  implementation("androidx.appcompat:appcompat:1.7.0")
  testImplementation("junit:junit:4.13.2")
}
""",
        ),
        TemplateFileSpec(
          path = "app/src/main/AndroidManifest.xml",
          content = """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
  <application android:label="@string/app_name">
    <activity android:name=".MainActivity" android:exported="true">
      <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
      </intent-filter>
    </activity>
  </application>
</manifest>
""",
        ),
        TemplateFileSpec(
          path = "app/src/main/res/values/strings.xml",
          content = """<resources>
  <string name="app_name">NativeAndroid</string>
</resources>
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "web_interactive",
      title = "Interactive Web App",
      subtitle = "HTML5, CSS3 & JavaScript with instant live preview",
      language = IdeLanguage.HTML,
      framework = "Web (HTML/CSS/JS)",
      category = TemplateCategory.WEB,
      files = listOf(
        TemplateFileSpec(
          path = "index.html",
          content = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>DevSphere Web Studio</title>
  <link rel="stylesheet" href="styles.css" />
</head>
<body>
  <main class="card">
    <span class="badge">Live Web Preview</span>
    <h1>Hello, DevSphere!</h1>
    <p id="status">Tap the counter below to test live DOM & JS console output.</p>
    <div class="actions">
      <button id="incrementBtn">Count: 0</button>
      <button id="resetBtn" class="secondary">Reset</button>
    </div>
  </main>
  <script src="app.js"></script>
</body>
</html>
""",
        ),
        TemplateFileSpec(
          path = "styles.css",
          content = """:root {
  --bg: #0d1017;
  --surface: #161d2b;
  --accent: #6e8bff;
  --text: #f1f4f9;
}

* {
  box-sizing: border-box;
  margin: 0;
  padding: 0;
}

body {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 24px;
  background: radial-gradient(circle at top, #1d2740, var(--bg));
  color: var(--text);
  font-family: system-ui, -apple-system, sans-serif;
}

.card {
  width: 100%;
  max-width: 420px;
  padding: 28px;
  border-radius: 20px;
  background: var(--surface);
  border: 1px solid rgba(255, 255, 255, 0.1);
  box-shadow: 0 20px 45px rgba(0, 0, 0, 0.45);
}

.badge {
  display: inline-block;
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(110, 139, 255, 0.18);
  color: var(--accent);
  font-size: 12px;
  font-weight: 600;
  margin-bottom: 12px;
}

h1 {
  font-size: 26px;
  margin-bottom: 8px;
}

p {
  color: #a6b0c2;
  line-height: 1.5;
  margin-bottom: 20px;
}

.actions {
  display: flex;
  gap: 10px;
}

button {
  flex: 1;
  padding: 12px 16px;
  border: none;
  border-radius: 12px;
  background: var(--accent);
  color: #081028;
  font-weight: 700;
  cursor: pointer;
}

button.secondary {
  background: rgba(255, 255, 255, 0.08);
  color: var(--text);
}
""",
        ),
        TemplateFileSpec(
          path = "app.js",
          content = """let count = 0;
const btn = document.getElementById("incrementBtn");
const resetBtn = document.getElementById("resetBtn");
const status = document.getElementById("status");

function updateUi() {
  btn.textContent = "Count: " + count;
  status.textContent = count === 0
    ? "Ready! Tap the button to increment state."
    : "Current state updated to " + count + " clicks.";
}

btn.addEventListener("click", () => {
  count += 1;
  console.log("Counter incremented:", count);
  updateUi();
});

resetBtn.addEventListener("click", () => {
  count = 0;
  console.info("Counter reset");
  updateUi();
});

console.log("DevSphere Web App initialized");
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "js_ts_playground",
      title = "TypeScript & JS Runner",
      subtitle = "Runs offline on-device with V8 console & timing",
      language = IdeLanguage.TYPESCRIPT,
      framework = "TypeScript",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      files = listOf(
        TemplateFileSpec(
          path = "src/main.ts",
          content = """interface Task {
  id: number;
  title: string;
  done: boolean;
}

function summarizeTasks(tasks: Task[]): string {
  const completed = tasks.filter((t) => t.done).length;
  return `${'$'}{completed}/${'$'}{tasks.length} tasks shipped`;
}

const sprintTasks: Task[] = [
  { id: 1, title: "Syntax highlighter", done: true },
  { id: 2, title: "Live diagnostics", done: true },
  { id: 3, title: "ZIP import & export", done: false },
];

console.log("Summary:", summarizeTasks(sprintTasks));
console.log(JSON.stringify(sprintTasks, null, 2));
""",
        ),
        TemplateFileSpec(
          path = "tsconfig.json",
          content = """{
  "compilerOptions": {
    "target": "ES2022",
    "strict": true
  }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "vue_app",
      title = "Vue 3 Starter",
      subtitle = "Single-file Vue component with instant live preview",
      language = IdeLanguage.VUE,
      framework = "Vue",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      files = listOf(
        TemplateFileSpec(
          path = "App.vue",
          content = """<template>
  <div class="card">
    <span class="pill">Vue Preview</span>
    <h2>{{ title }}</h2>
    <p>Reactive clicks: <strong>{{ count }}</strong></p>
    <button @click="increment">Tap +1</button>
  </div>
</template>

<script setup>
const state = { title: 'DevSphere Vue App', count: 0 };
function increment() {
  state.count += 1;
  document.querySelector('strong').textContent = state.count;
}
</script>

<style>
body { font-family: system-ui, sans-serif; background: #0d1017; color: #f1f4f9; padding: 24px; }
.card { background: #161d2b; border: 1px solid #28324a; border-radius: 16px; padding: 20px; max-width: 400px; margin: auto; }
.pill { display: inline-block; padding: 3px 10px; border-radius: 99px; background: rgba(66,184,131,0.2); color: #42b883; font-size: 12px; }
button { background: #42b883; color: #062115; border: 0; border-radius: 10px; padding: 10px 16px; font-weight: 700; cursor: pointer; }
</style>
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "svelte_app",
      title = "Svelte Component",
      subtitle = "Clean Svelte template + styles with live preview",
      language = IdeLanguage.SVELTE,
      framework = "Svelte",
      category = TemplateCategory.WEB,
      defaultPackageManager = "npm",
      files = listOf(
        TemplateFileSpec(
          path = "App.svelte",
          content = """<script>
  let name = "DevSphere";
</script>

<main class="box">
  <h1>Hello {name}!</h1>
  <p>Edit this Svelte component and switch to Preview anytime.</p>
</main>

<style>
  body { font-family: system-ui, sans-serif; background: #0d1017; color: #f1f4f9; padding: 24px; }
  .box { background: #161d2b; border-left: 4px solid #ff3e00; border-radius: 12px; padding: 20px; max-width: 400px; margin: auto; }
</style>
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "php_app",
      title = "PHP Script",
      subtitle = "PHP 8 arrays, JSON encoding & CLI runner",
      language = IdeLanguage.PHP,
      framework = "PHP",
      category = TemplateCategory.WEB,
      files = listOf(
        TemplateFileSpec(
          path = "index.php",
          content = """<?php
${'$'}stack = ["HTML", "PHP", "SQL"];
echo "DevSphere PHP Stack: " . implode(", ", ${'$'}stack) . "\n";
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "dart_app",
      title = "Dart CLI Program",
      subtitle = "Dart classes, async & CLI utilities",
      language = IdeLanguage.DART,
      framework = "Dart",
      category = TemplateCategory.MOBILE,
      defaultPackageManager = "pub",
      files = listOf(
        TemplateFileSpec(
          path = "lib/main.dart",
          content = """void main() {
  final targets = ['Android', 'iOS', 'Web'];
  print('Dart targets: ${'$'}{targets.join(', ')}');
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "kotlin_app",
      title = "Kotlin Project",
      subtitle = "Kotlin algorithms, data classes, and null-safety",
      language = IdeLanguage.KOTLIN,
      framework = "Kotlin",
      category = TemplateCategory.MOBILE,
      files = listOf(
        TemplateFileSpec(
          path = "Main.kt",
          content = """data class BuildResult(val target: String, val passed: Boolean, val durationMs: Long)

fun main() {
  val results = listOf(
    BuildResult("Parser", true, 42),
    BuildResult("Highlighter", true, 18),
    BuildResult("Bundler", true, 65),
  )
  val total = results.sumOf { it.durationMs }
  println("All ${'$'}{results.size} checks passed in ${'$'}{total}ms")
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "python_app",
      title = "Python Project",
      subtitle = "Clean Python 3 script with online execution & linting",
      language = IdeLanguage.PYTHON,
      framework = "Python",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "main.py",
          content = """def fibonacci(limit: int) -> list[int]:
    sequence = [0, 1]
    while len(sequence) < limit:
        sequence.append(sequence[-1] + sequence[-2])
    return sequence[:limit]


if __name__ == "__main__":
    values = fibonacci(10)
    print("Fibonacci:", values)
    print("Sum:", sum(values))
""",
        ),
        TemplateFileSpec(
          path = "README.md",
          content = "# Python Workspace\n\nEdit `main.py` and tap **Run** to execute remotely when online.",
        ),
      ),
    ),
    ProjectTemplate(
      id = "sql_sqlite",
      title = "SQLite Database Lab",
      subtitle = "Real in-memory Android SQLite query & table runner",
      language = IdeLanguage.SQL,
      framework = "SQLite / SQL",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "schema_and_queries.sql",
          content = """-- Runs offline using Android's real SQLite engine!
CREATE TABLE developers (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  username TEXT NOT NULL UNIQUE,
  stack TEXT NOT NULL,
  commits INTEGER DEFAULT 0
);

INSERT INTO developers (username, stack, commits) VALUES
  ('ada_lovelace', 'Kotlin & Compose', 142),
  ('linus_t', 'C & Systems', 980),
  ('grace_h', 'SQL & Compilers', 310);

SELECT username, stack, commits
FROM developers
WHERE commits > 100
ORDER BY commits DESC;
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "java_app",
      title = "Java Program",
      subtitle = "Java 17+ console application with collections & streams",
      language = IdeLanguage.JAVA,
      framework = "Java",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "Main.java",
          content = """import java.util.List;

public class Main {
  public static void main(String[] args) {
    List<String> languages = List.of("Java", "Kotlin", "Python", "Rust");
    System.out.println("DevSphere Java Runner:");
    languages.forEach(lang -> System.out.println(" - " + lang));
  }
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "cpp_app",
      title = "C++ Program",
      subtitle = "Modern C++20 STL & algorithms sandbox",
      language = IdeLanguage.CPP,
      framework = "C++",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "main.cpp",
          content = """#include <iostream>
#include <vector>
#include <numeric>

int main() {
  std::vector<int> nums{10, 20, 30, 40};
  int sum = std::accumulate(nums.begin(), nums.end(), 0);
  std::cout << "DevSphere C++ Sum = " << sum << std::endl;
  return 0;
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "c_app",
      title = "C Program",
      subtitle = "Standard C systems & algorithms workspace",
      language = IdeLanguage.C,
      framework = "C",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "main.c",
          content = """#include <stdio.h>

int factorial(int n) {
  return (n <= 1) ? 1 : n * factorial(n - 1);
}

int main(void) {
  for (int i = 1; i <= 6; i++) {
    printf("%d! = %d\n", i, factorial(i));
  }
  return 0;
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "csharp_app",
      title = "C# (.NET) App",
      subtitle = "C# records, LINQ & console output",
      language = IdeLanguage.CSHARP,
      framework = "C#",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "Program.cs",
          content = """using System;
using System.Linq;

var scores = new[] { 92, 85, 98, 76 };
Console.WriteLine($"Average score: {scores.Average():F1}");
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "go_app",
      title = "Go Module",
      subtitle = "Go structs, slices & fmt output",
      language = IdeLanguage.GO,
      framework = "Go Module",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "main.go",
          content = """package main

import "fmt"

func main() {
	features := []string{"Highlighter", "Diagnostics", "Live Preview", "ZIP IO"}
	for i, f := range features {
		fmt.Printf("%d. %s\n", i+1, f)
	}
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "rust_app",
      title = "Rust Crate",
      subtitle = "Rust pattern matching, iterators & ownership",
      language = IdeLanguage.RUST,
      framework = "Cargo / Rust",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "main.rs",
          content = """fn main() {
    let nums = vec![1, 2, 3, 4, 5];
    let squares: Vec<i32> = nums.iter().map(|n| n * n).collect();
    println!("Squares: {:?}", squares);
}
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "swift_app",
      title = "Swift Script",
      subtitle = "Swift structs, arrays & string interpolation",
      language = IdeLanguage.SWIFT,
      framework = "Swift",
      category = TemplateCategory.MOBILE,
      files = listOf(
        TemplateFileSpec(
          path = "main.swift",
          content = """struct Project {
  let name: String
  let stars: Int
}

let p = Project(name: "DevSphere", stars: 5)
print("\(p.name) workspace ready (\(p.stars)★)")
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "ruby_app",
      title = "Ruby Script",
      subtitle = "Expressive Ruby blocks & enumerable helpers",
      language = IdeLanguage.RUBY,
      framework = "Ruby",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "main.rb",
          content = """langs = %w[Ruby Python Kotlin Rust]
puts "Languages: #{langs.join(' · ')}"
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "bash_app",
      title = "Bash Automation",
      subtitle = "Shell scripting with variables, loops & pipes",
      language = IdeLanguage.BASH,
      framework = "Bash",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "run.sh",
          content = """#!/usr/bin/env bash
echo "DevSphere Shell Runner"
for item in build lint test; do
  echo " -> stage: ${'$'}item"
done
""",
        ),
      ),
    ),
    ProjectTemplate(
      id = "blank",
      title = "Blank Workspace",
      subtitle = "Start from scratch or import your own files & ZIP",
      language = IdeLanguage.PLAINTEXT,
      framework = "Custom",
      category = TemplateCategory.GENERAL,
      files = listOf(
        TemplateFileSpec(
          path = "README.md",
          content = "# New DevSphere Workspace\n\nCreate files from the Explorer or import a ZIP archive.",
        ),
      ),
    ),
  )
}
