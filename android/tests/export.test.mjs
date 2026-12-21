import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import vm from 'node:vm';

const source = readFileSync(new URL('../app/src/main/assets/export.js', import.meta.url), 'utf8');
const origin = 'https://new-jlpt-pratice.applicat.cloud';
const local = 'blob:' + origin + '/example';

function page(blob) {
  const listeners = {}, messages = [], requests = [];
  const window = { addEventListener(name, callback) { listeners[name] = callback; } };
  window.top = window;
  class FileReader {
    async readAsDataURL(chunk) {
      const content = Buffer.from(await chunk.arrayBuffer()).toString('base64');
      this.result = 'data:application/octet-stream;base64,' + content;
      this.onload();
    }
  }
  vm.runInNewContext(source, {
    window, document: window, location: { origin }, FileReader,
    fetch: async url => { requests.push(url); return { blob: async () => blob }; },
  });
  listeners.message({ data: 'jlpt-export-port', ports: [{ postMessage: value => messages.push(value) }] });
  return {
    messages, requests,
    async click(href) {
      let prevented = false;
      await listeners.click({
        target: { closest: () => ({ href, download: 'jlpt.pdf' }) },
        preventDefault() { prevented = true; },
      });
      return prevented;
    },
  };
}

test('a document larger than 96 KiB is sent in bounded chunks without losing bytes', async () => {
  const original = Buffer.alloc(96 * 1024 + 613);
  for (let i = 0; i < original.length; i++) original[i] = i % 251;
  const view = page(new Blob([original]));
  assert.equal(await view.click(local), true);
  assert.deepEqual(view.requests, [local]);
  const [header, ...parts] = view.messages;
  assert.deepEqual(JSON.parse(header), { name: 'jlpt.pdf', size: original.length });
  const chunks = parts.map(value => Buffer.from(value, 'base64'));
  assert.deepEqual(chunks.map(chunk => chunk.length), [96 * 1024, 613]);
  assert.deepEqual(Buffer.concat(chunks), original);
});

test('remote links and foreign blob URLs cannot use the export channel', async () => {
  const view = page(new Blob(['x']));
  for (const url of ['https://example.org/file', 'blob:https://example.org/file', 'blob:' + origin + '.example.org/file']) {
    assert.equal(await view.click(url), false);
  }
  assert.deepEqual(view.requests, []);
  assert.deepEqual(view.messages, []);
});

test('empty and oversized documents are rejected before any file data is sent', async () => {
  for (const size of [0, 24 * 1024 * 1024 + 1]) {
    const view = page({ size });
    assert.equal(await view.click(local), true);
    assert.deepEqual(view.messages, ['!']);
  }
});
