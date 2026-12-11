import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import express from "express";
import { createServer } from "node:http";
import { createAssistantRouter } from "../src/service.js";

process.env.OPENAI_API_KEY = "test-key";

let server;
let origin;

before(async () => {
  const app = express();
  app.use(express.json());
  app.use("/api", createAssistantRouter({
    fetchImpl: async (url, options) => {
      if (url === "https://api.github.com/user") return jsonResponse({ login: "test-user" });
      if (url.endsWith("/branches?per_page=100")) {
        return jsonResponse([{ name: "main", commit: { sha: "base-sha" } }]);
      }
      if (url.endsWith("/git/ref/heads/main") && (!options.method || options.method === "GET")) {
        return jsonResponse({ object: { sha: "base-sha" } });
      }
      if (url.endsWith("/git/commits/base-sha")) return jsonResponse({ tree: { sha: "old-tree" } });
      if (url.endsWith("/git/blobs") && options.method === "POST") {
        assert.deepEqual(JSON.parse(options.body), {
          content: "updated README",
          encoding: "utf-8"
        });
        return jsonResponse({ sha: "new-blob" });
      }
      if (url.endsWith("/git/trees") && options.method === "POST") {
        const request = JSON.parse(options.body);
        assert.equal(request.base_tree, "old-tree");
        assert.equal(request.tree[0].sha, "new-blob");
        return jsonResponse({ sha: "new-tree" });
      }
      if (url.endsWith("/git/commits") && options.method === "POST") {
        assert.deepEqual(JSON.parse(options.body).parents, ["base-sha"]);
        return jsonResponse({ sha: "new-commit", html_url: "https://github.com/choghara/DriveDeckLauncher/commit/new-commit" });
      }
      if (url.endsWith("/git/refs/heads/main") && options.method === "PATCH") {
        assert.deepEqual(JSON.parse(options.body), { sha: "new-commit", force: false });
        return jsonResponse({});
      }
      if (url.endsWith("/git/trees/base-sha?recursive=1")) {
        return jsonResponse({ truncated: false, tree: [{ path: "README.md", type: "blob" }] });
      }
      if (url.includes("/contents/README.md?ref=base-sha")) {
        return jsonResponse({ encoding: "base64", content: Buffer.from("# test repo").toString("base64") });
      }
      if (url === "https://api.openai.com/v1/chat/completions") {
        const request = JSON.parse(options.body);
        assert.match(request.messages.at(-1).content, /# test repo/);
        return jsonResponse({
          choices: [{ message: { content: JSON.stringify({ answer: "Found the README.", changes: [] }) } }]
        });
      }
      throw new Error(`Unexpected request: ${url}`);
    }
  }));
  app.use((error, _request, response, _next) => {
    response.status(error.statusCode || 500).json({ error: error.message });
  });
  server = createServer(app);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  origin = `http://127.0.0.1:${server.address().port}`;
});

after(async () => {
  await new Promise((resolve) => server.close(resolve));
});

test("lists the authenticated repository's branches", async () => {
  const response = await fetch(`${origin}/api/branches?owner=choghara&repo=DriveDeckLauncher`, {
    headers: { Authorization: "Bearer test-token" }
  });
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { branches: [{ name: "main", sha: "base-sha" }] });
});

test("answers using repository context without proposing unapproved edits", async () => {
  const response = await fetch(`${origin}/api/chat`, {
    method: "POST",
    headers: { Authorization: "Bearer test-token", "Content-Type": "application/json" },
    body: JSON.stringify({
      owner: "choghara",
      repo: "DriveDeckLauncher",
      branch: "main",
      baseSha: "base-sha",
      question: "Summarize this repository",
      history: []
    })
  });
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), {
    answer: "Found the README.",
    changes: [],
    baseSha: "base-sha"
  });
});

test("rejects a stale branch before creating any commit", async () => {
  const response = await fetch(`${origin}/api/apply`, {
    method: "POST",
    headers: { Authorization: "Bearer test-token", "Content-Type": "application/json" },
    body: JSON.stringify({
      owner: "choghara",
      repo: "DriveDeckLauncher",
      branch: "main",
      baseSha: "old-sha",
      changes: [{ path: "README.md", content: "updated" }]
    })
  });
  assert.equal(response.status, 409);
  assert.match((await response.json()).error, /branch changed/i);
});

test("commits an approved proposal atomically to the selected branch", async () => {
  const response = await fetch(`${origin}/api/apply`, {
    method: "POST",
    headers: { Authorization: "Bearer test-token", "Content-Type": "application/json" },
    body: JSON.stringify({
      owner: "choghara",
      repo: "DriveDeckLauncher",
      branch: "main",
      baseSha: "base-sha",
      changes: [{ path: "README.md", content: "updated README" }]
    })
  });
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), {
    commit: "new-commit",
    url: "https://github.com/choghara/DriveDeckLauncher/commit/new-commit"
  });
});

test("rejects unsafe edit paths", async () => {
  const response = await fetch(`${origin}/api/apply`, {
    method: "POST",
    headers: { Authorization: "Bearer test-token", "Content-Type": "application/json" },
    body: JSON.stringify({
      owner: "choghara",
      repo: "DriveDeckLauncher",
      branch: "main",
      baseSha: "base-sha",
      changes: [{ path: "../outside.txt", content: "not allowed" }]
    })
  });
  assert.equal(response.status, 400);
});

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" }
  });
}
