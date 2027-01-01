// SPDX-License-Identifier: AGPL-3.0-only
// Run from the repo root with jsdom installed, e.g.
// npm install --prefix /tmp/animated-tests --ignore-scripts jsdom@26
// NODE_PATH=/tmp/animated-tests/node_modules node --test scripts/test_source_groups.cjs
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { test } = require('node:test');
const { setImmediate: settle } = require('node:timers/promises');
const { JSDOM } = require('jsdom');

const page = readFileSync(join(__dirname,
    '../app/shared/ui-tv/src/androidMain/kotlin/ui/remote/RemoteControlPage.kt'), 'utf8');
const script = page.split('private val SOURCES_SCRIPT = """')[1].split('"""')[0];

async function openGroup(t, rows) {
    const dom = new JSDOM('<div id="src-list"></div><div id="src-add"></div>' +
        '<span id="add-title"></span><button id="add-back"></button>',
        { runScripts: 'outside-only', url: 'https://console.example/' });
    const win = dom.window;
    t.after(() => win.close());
    const sources = rows.map(([id, enabled, loginRequired = false]) => ({
        id, name: id, enabled, loginRequired, factoryId: 'rule', loginHost: 'example.org',
    }));
    const requests = [];
    Object.assign(win, {
        T: (text, ...args) => text.replace(/\{(\d+)\}/g, (_, i) => args[i]),
        esc: String, ICONS: {}, srcIcon: () => '', toast: () => {},
        fail: assert.fail, failRead: assert.fail,
        getJson: async () => ({ sources }),
        post: async (path, { ids, enabled }) => {
            requests.push([path, ids, enabled]);
            for (const source of sources) {
                if (ids.split('\n').includes(source.id)) source.enabled = enabled === '1';
            }
            return { ok: true };
        },
    });
    const find = selector => win.document.querySelector(selector);
    win.eval(script);
    win.loadSources();
    await settle();
    find('[data-view-group="type"]').click();
    return { find, toggle: () => find('[data-gtoggle="rule"]'), requests };
}

test('a signed-out source cannot trap the group switch in the partial state', async t => {
    const { toggle, requests, find } = await openGroup(t, [['A', true], ['B', false, true]]);
    assert.equal(find('.src-gt small').textContent, '已启用 1/2');
    assert.equal(toggle().indeterminate, false);
    assert.equal(toggle().checked, true);
    toggle().click();
    await settle();
    assert.deepEqual(requests, [['api/sources/enable', 'A', '0']]);
    assert.equal(toggle().checked, false);
    toggle().click();
    await settle();
    assert.deepEqual(requests[1], ['api/sources/enable', 'A', '1']);
    assert.equal(find('[data-id="B"] [data-act="enable"]').checked, false);
});

test('a group with only signed-out sources is disabled but still selectable', async t => {
    const { toggle, requests, find } = await openGroup(t, [['A', true, true], ['B', false, true]]);
    assert.equal(toggle().disabled, true);
    toggle().click();
    await settle();
    assert.deepEqual(requests, []);
    find('[data-bulk="start"]').click();
    find('[data-gpick="rule"]').click();
    assert.equal(find('.src-count').textContent, '已选 2 个');
});

test('mixed editable sources keep partial state and skip unchanged or locked rows', async t => {
    const { toggle, requests } = await openGroup(t, [['A', true], ['B', false], ['C', true, true]]);
    assert.equal(toggle().indeterminate, true);
    toggle().click();
    await settle();
    assert.deepEqual(requests, [['api/sources/enable', 'B', '1']]);
    assert.equal(toggle().checked, true);
    toggle().click();
    await settle();
    assert.deepEqual(requests[1], ['api/sources/enable', 'A\nB', '0']);
    assert.equal(toggle().indeterminate, false);
    assert.equal(toggle().checked, false);
});
