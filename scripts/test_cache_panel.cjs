// SPDX-License-Identifier: AGPL-3.0-only
// npm install --prefix /tmp/animated-tests --ignore-scripts jsdom@26
// NODE_PATH=/tmp/animated-tests/node_modules node --test scripts/test_cache_panel.cjs
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { test } = require('node:test');
const { setImmediate: settle } = require('node:timers/promises');
const { JSDOM } = require('jsdom');

const page = readFileSync(join(__dirname,
    '../app/shared/ui-tv/src/androidMain/kotlin/ui/remote/RemoteControlPage.kt'), 'utf8');
const script = page.split('private val CACHE_SCRIPT = """')[1].split('"""')[0];

function panel(t) {
    const dom = new JSDOM(`
        <button data-cache="11" data-title="A"></button><button data-cache="22" data-title="B"></button>
        <div id="cache-sheet" hidden><span id="cache-title"></span><button id="cache-back"></button>
        <button id="cache-close"></button><div id="cache-body"></div></div>`,
        { runScripts: 'outside-only', url: 'https://console.example/' });
    const win = dom.window;
    t.after(() => win.close());
    const reads = [], writes = [], timers = new Map();
    const find = selector => win.document.querySelector(selector);
    Object.assign(win, {
        T: (text, ...args) => text.replace(/\{(\d+)\}/g, (_, i) => args[i]),
        esc: String, toast: () => {}, fail: assert.fail,
        srcTypes: () => [], emptySrcChips: () => ({ toggle: '' }),
        sheets: { open: el => el.hidden = false, close: el => el.hidden = true },
        setHtml: (el, html) => { if (el._h !== html) el.innerHTML = el._h = html; },
        getJson: url => new Promise((resolve, reject) => reads.push({ url, resolve, reject })),
        post: (url, body) => new Promise((resolve, reject) => writes.push({ url, body, resolve, reject })),
        confirm: () => true,
        setTimeout: (fn, ms) => { const id = Symbol(); timers.set(id, { fn, ms }); return id; },
        clearTimeout: id => timers.delete(id),
    });
    win.eval(script);
    return { find, click: selector => find(selector).click(), reads, writes, timers };
}

function episodes(title, ...ids) {
    return { ok: true, title, episodes: ids.map(id => ({ id, status: 'none', label: 'EP ' + id })) };
}

test('a late episode list cannot mix a previous title and episode with the current subject', async t => {
    const { click, find, reads, writes, timers } = panel(t);
    click('[data-cache="11"]');
    click('#cache-close');
    click('[data-cache="22"]');
    assert.deepEqual(reads.map(r => r.url), ['api/cache?subject=11', 'api/cache?subject=22']);
    reads[1].resolve(episodes('B', 222));
    await settle();
    reads[0].resolve(episodes('A', 111));
    await settle();
    click('[data-pick]');
    click('#cache-auto');
    assert.equal(writes[0].url, 'api/cache/auto');
    assert.deepEqual({ ...writes[0].body }, { subject: '22', episodes: '222' });
    assert.equal(find('#cache-title').textContent, '缓存 · B');
    assert.equal(timers.size, 1);
});

test('closing and reopening the same subject discards old failures and keeps current retries', async t => {
    const { click, reads, timers } = panel(t);
    click('[data-cache="11"]');
    click('#cache-close');
    click('[data-cache="11"]');
    reads[0].reject(new Error('old timeout'));
    await settle();
    assert.equal(timers.size, 0);
    reads[1].reject(new Error('current timeout'));
    await settle();
    assert.equal(timers.size, 1);
    const retry = timers.values().next().value;
    assert.equal(retry.ms, 4000);
    retry.fn();
    assert.equal(reads[2].url, 'api/cache?subject=11');
    click('#cache-close');
    reads[2].resolve(episodes('A', 111));
    await settle();
    assert.equal(timers.size, 0);
});

test('a slow resource search cannot overwrite results for a different episode', async t => {
    const { click, find, reads, timers } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve(episodes('A', 111, 112));
    await settle();
    click('[data-ep="111"]');
    click('#cache-back');
    reads[2].resolve(episodes('A', 111, 112));
    await settle();
    click('[data-ep="112"]');
    assert.match(reads[3].url, /episode=112&/);
    reads[3].resolve({ ok: false, message: 'Episode 112 unavailable' });
    await settle();
    reads[1].resolve({ ok: false, message: 'Episode 111 unavailable' });
    await settle();
    assert.equal(find('#cc-list').textContent, 'Episode 112 unavailable');
    assert.equal(timers.size, 1);
});

test('late success from an earlier batch cannot clear a new selection', async t => {
    const { click, reads, writes, find } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve(episodes('A', 111));
    await settle();
    click('[data-pick="111"]');
    click('#cache-auto');
    click('#cache-close');
    click('[data-cache="22"]');
    reads[1].resolve(episodes('B', 222));
    await settle();
    click('[data-pick="222"]');
    writes[0].resolve({ ok: true });
    await settle();
    assert.equal(reads.length, 2);
    assert.equal(find('[data-pick="222"]').checked, true);
    click('#cache-auto');
    assert.deepEqual({ ...writes[1].body }, { subject: '22', episodes: '222' });
});

test('only the latest resource filter response may redraw the same episode', async t => {
    const { click, find, reads, timers } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve(episodes('A', 111));
    await settle();
    click('[data-ep="111"]');
    const results = (...items) => ({
        ok: true, sources: [],
        groups: [{ id: 'local', kind: 'cache', name: 'Local', total: items.length,
            items: items.map(id => ({ id, title: id })) }],
    });
    reads[1].resolve(results('normal'));
    await settle();
    click('[data-cf="ex"]');
    click('[data-cf="ex"]');
    assert.match(reads[2].url, /&ex=1&/);
    assert.equal(reads[3].url, reads[1].url);
    reads[3].resolve(results('normal'));
    await settle();
    reads[2].resolve(results('normal', 'excluded'));
    await settle();
    assert.ok(find('[data-mid="normal"]'));
    assert.equal(find('[data-mid="excluded"]'), null);
    assert.equal(timers.size, 1);
});

test('a batch can finish after a periodic refresh on the same page', async t => {
    const { click, reads, writes, find, timers } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve(episodes('A', 111));
    await settle();
    click('[data-pick="111"]');
    click('#cache-auto');
    timers.values().next().value.fn();
    reads[1].resolve(episodes('A', 111));
    await settle();
    writes[0].resolve({ ok: true });
    await settle();
    assert.equal(reads[2].url, 'api/cache?subject=11');
    reads[2].resolve(episodes('A', 111));
    await settle();
    assert.equal(find('[data-pick="111"]').checked, false);
    assert.equal(find('#cache-auto').disabled, true);
    assert.equal(timers.size, 1);
});

test('successful submission preserves episodes selected afterward on the same page', async t => {
    const { click, reads, writes, find } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve(episodes('A', 111, 112));
    await settle();
    click('[data-pick="111"]');
    click('#cache-auto');
    click('[data-pick="112"]');
    writes[0].resolve({ ok: true });
    await settle();
    reads[1].resolve(episodes('A', 111, 112));
    await settle();
    assert.equal(find('[data-pick="111"]').checked, false);
    assert.equal(find('[data-pick="112"]').checked, true);
    click('#cache-auto');
    assert.deepEqual({ ...writes[1].body }, { subject: '11', episodes: '112' });
});

test('a selection changed after submission remains selected even if it was in the original batch', async t => {
    const { click, reads, writes, find } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve(episodes('A', 111, 112));
    await settle();
    click('[data-pick="111"]');
    click('#cache-auto');
    click('[data-pick="111"]');
    click('[data-pick="111"]');
    writes[0].resolve({ ok: true });
    await settle();
    reads[1].resolve(episodes('A', 111, 112));
    await settle();
    assert.equal(find('[data-pick="111"]').checked, true);
});

test('a rejected batch preserves selection and allows immediate retry', async t => {
    const { click, reads, writes, find } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve(episodes('A', 111));
    await settle();
    click('[data-pick="111"]');
    click('#cache-auto');
    writes[0].resolve({ ok: false, message: 'busy' });
    await settle();
    assert.equal(find('#cache-auto').disabled, false);
    click('#cache-auto');
    assert.equal(writes.length, 2);
    assert.equal(writes[1].body.episodes, '111');
});

test('stop sends the displayed subject and unique batch instead of requesting inferred deletions', async t => {
    const { click, reads, writes } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve({ ...episodes('A', 111), batch: { id: 'batch-A', running: true, done: 0, total: 1, failures: [] } });
    await settle();
    click('.cache-cancel');
    assert.deepEqual({ ...writes[0].body }, { subject: '11', batch: 'batch-A' });
    assert.equal(writes[0].url, 'api/cache/auto-cancel');
});

test('a stale console without a batch identity must refresh before stop is available', async t => {
    const { click, reads, writes } = panel(t);
    click('[data-cache="11"]');
    reads[0].resolve({ ...episodes('A', 111), batch: { running: true, done: 0, total: 1, failures: [] } });
    await settle();
    click('.cache-cancel');
    assert.equal(writes.length, 0);
    assert.equal(reads.length, 2);
});
