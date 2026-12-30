import type { NextConfig } from "next";

// Endereço da API Kotlin. No seu PC é o localhost:8091; em produção vem da
// variável de ambiente API_URL.
const apiUrl = process.env.API_URL ?? "http://localhost:8091";

const nextConfig: NextConfig = {
  poweredByHeader: false,
  // Sem o selo "N" do modo de desenvolvimento por cima das telas.
  devIndicators: false,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },

  // O navegador sempre fala com o próprio site (/api/...) e o Next.js
  // repassa para a API: os cookies de login ficam no domínio do site (sem
  // CORS) e o endereço real da API não aparece.
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${apiUrl}/api/:path*` }];
  },

  async headers() {
    return [
      {
        source: "/:path*",
        headers: [
          { key: "X-Frame-Options", value: "DENY" },
          { key: "Content-Security-Policy", value: "frame-ancestors 'none'" },
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
          { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=()" },
        ],
      },
      {
        // O link do funcionário carrega um segredo na URL: não vaza no Referer.
        source: "/f/:token*",
        headers: [
          { key: "Referrer-Policy", value: "no-referrer" },
          { key: "X-Robots-Tag", value: "noindex, nofollow" },
        ],
      },
    ];
  },
};

export default nextConfig;
