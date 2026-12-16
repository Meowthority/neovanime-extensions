#!/usr/bin/env python3
"""Deploy repo/ files to Cloudflare KV + Worker neovanime-extensions."""
import base64, json, subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
REPO = ROOT / "repo"
CLI = "/opt/hatch/bin/cloudflare"
WORKER = "neovanime-extensions"
KV_TITLE = "neovanime-extensions-db"

WORKER_CODE = r"""
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    let path = decodeURIComponent(url.pathname).replace(/^\/+/, "");
    if (!path) path = "catalog.json";
    if (path === "anime") path = "anime/store.json";
    if (path === "manga") path = "manga/index.min.json";
    const value = await env.EXT_KV.get(path, { type: "arrayBuffer" });
    if (!value) return new Response("Not found: " + path, { status: 404, headers: {"content-type":"text/plain; charset=utf-8"} });
    let type = "application/octet-stream";
    if (path.endsWith(".json")) type = "application/json; charset=utf-8";
    else if (path.endsWith(".apk")) type = "application/vnd.android.package-archive";
    else if (path.endsWith(".png")) type = "image/png";
    return new Response(value, { headers: {
      "content-type": type,
      "cache-control": path.endsWith(".json") ? "public, max-age=300" : "public, max-age=86400",
      "access-control-allow-origin": "*",
      "x-content-type-options": "nosniff"
    }});
  }
};
"""

def execute(code):
    args = json.dumps({"code": code})
    out = subprocess.check_output([CLI, "execute", "--arguments-json", args], text=True)
    print(out[:2000])
    return json.loads(out) if out.strip().startswith("{") else out

def main():
    # Create/find KV namespace and deploy worker in one call.
    code = f"""
async () => {{
  const list = await cloudflare.request({{method:"GET", path:`/accounts/${{accountId}}/storage/kv/namespaces`, query:{{per_page:100}}}});
  let ns = (list.result || []).find(x => x.title === {json.dumps(KV_TITLE)});
  if (!ns) {{
    const created = await cloudflare.request({{method:"POST", path:`/accounts/${{accountId}}/storage/kv/namespaces`, body:{{title:{json.dumps(KV_TITLE)}}}}});
    ns = created.result;
  }}
  const metadata = {{main_module:"worker.js", compatibility_date:"2026-01-01",
    bindings:[{{type:"kv_namespace", name:"EXT_KV", namespace_id: ns.id}}]}};
  const form = new FormData();
  form.append("metadata", new Blob([JSON.stringify(metadata)], {{type:"application/json"}}));
  form.append("worker.js", new Blob([{json.dumps(WORKER_CODE)}], {{type:"application/javascript+module"}}), "worker.js");
  const deployed = await cloudflare.request({{method:"PUT", path:`/accounts/${{accountId}}/workers/scripts/{WORKER}`, body:form}});
  const sub = await cloudflare.request({method:"POST", path:`/accounts/${accountId}/workers/scripts/{WORKER}/subdomain`, body:{enabled:true}});
  return {{namespaceId: ns.id, namespaceTitle: ns.title, worker: deployed.result?.id || "{WORKER}", success: deployed.success, subdomainEnabled: sub.result?.enabled}};
}}
"""
    result = execute(code)
    # CLI may wrap result; find namespace id recursively.
    def find_ns(obj):
        if isinstance(obj, dict):
            if obj.get("namespaceId"): return obj["namespaceId"]
            for v in obj.values():
                r = find_ns(v)
                if r: return r
        if isinstance(obj, list):
            for v in obj:
                r = find_ns(v)
                if r: return r
        if isinstance(obj, str):
            try: return find_ns(json.loads(obj))
            except Exception: return None
        return None
    ns_id = find_ns(result)
    if not ns_id:
        raise RuntimeError(f"namespace id not found in {result}")
    (ROOT / "cloudflare.json").write_text(json.dumps(
        {"worker": WORKER, "kvTitle": KV_TITLE, "kvNamespaceId": ns_id,
         "baseUrl": f"https://{WORKER}.realverizon.workers.dev"}, indent=2) + "\n")

    files = [p for p in sorted(REPO.rglob("*")) if p.is_file() and not p.name.endswith(".idsig")]
    batch = []
    batch_bytes = 0
    def flush(batch):
        if not batch: return
        payload = {str(p.relative_to(REPO)): base64.b64encode(p.read_bytes()).decode() for p in batch}
        code = f"""
async () => {{
  const files = {json.dumps(payload)};
  const out = [];
  for (const [key, b64] of Object.entries(files)) {{
    const bin = atob(b64); const bytes = new Uint8Array(bin.length);
    for (let i=0;i<bin.length;i++) bytes[i]=bin.charCodeAt(i);
    const r = await cloudflare.request({{method:"PUT",
      path:`/accounts/${{accountId}}/storage/kv/namespaces/{ns_id}/values/${{encodeURIComponent(key)}}`,
      body: bytes, contentType:"application/octet-stream"}});
    out.push({{key, success:r.success}});
  }}
  return out;
}}
"""
        execute(code)
    for p in files:
        size = p.stat().st_size
        if batch and batch_bytes + size > 55_000:
            flush(batch); batch = []; batch_bytes = 0
        batch.append(p); batch_bytes += size
    flush(batch)
    print(f"Deployed {len(files)} files to https://{WORKER}.realverizon.workers.dev")

if __name__ == "__main__":
    main()
