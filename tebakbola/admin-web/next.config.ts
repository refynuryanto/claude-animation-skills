import type { NextConfig } from "next";
// Situs statis: cukup diunggah sebagai folder. Keamanan ada di database (setiap RPC admin_* memeriksa admin).
const config: NextConfig = { output: "export", trailingSlash: true, turbopack: { root: __dirname } };
export default config;
