// SPDX-License-Identifier: AGPL-3.0-only
const assert = require('node:assert/strict');
const { test } = require('node:test');
const { setImmediate: settle } = require('node:timers/promises');
const { openConsole } = require('./remote_console.cjs');

async function reviews(t) {
    const ui = openConsole(t, 'REVIEW_SCRIPT');
    const box = ui.find('#cm-box');
    const opened = new Promise(resolve => box.addEventListener('toggle', resolve, { once: true }));
    box.open = true;
    await opened;
    const show = subjectId => ui.win.remoteHooks.render.forEach(fn => fn({ subjectId, collection: 'DOING', score: 7 }));
    const reads = () => ui.calls('api/player/review');
    return { ...ui, show, reads };
}

function review(subjectId, comment) {
    return { ok: true, loggedIn: true, subjectId, collection: 'DOING', score: 7, private: true, comment };
}

test('a previous review cannot overwrite the next subject or its draft', async t => {
    const { show, find, reads } = await reviews(t);
    show(31);
    show(42);
    reads()[1].respond(review(42, 'B'));
    await settle();
    find('#cm-rate textarea').value = 'new draft';
    reads()[0].respond(review(31, 'A'));
    await settle();
    assert.equal(find('#cm-rate textarea').value, 'new draft');
});

test('a delayed error cannot replace a fresh review after switching back', async t => {
    const { show, find, reads } = await reviews(t);
    show(31);
    show(42);
    show(31);
    reads()[2].respond(review(31, 'new A'));
    await settle();
    reads()[1].reject(new Error('timeout'));
    reads()[0].reject(new Error('timeout'));
    await settle();
    assert.equal(find('#cm-rate textarea')?.value, 'new A');
});

test('a review for a different subject returned by the TV cannot be edited', async t => {
    const { show, find, reads } = await reviews(t);
    show(31);
    reads()[0].respond(review(42, 'B'));
    await settle();
    assert.equal(find('#cm-rate'), null);
    assert.equal(find('[data-ctype]'), null);
    assert.doesNotMatch(find('#cm-body').textContent, /正在读取/);
    show(42);
    reads()[1].respond(review(42, 'B'));
    await settle();
    assert.equal(find('#cm-rate textarea').value, 'B');
});

for (const action of ['rate', 'collect']) {
    test(action + ' identifies the original subject and ignores completion after a switch', async t => {
        const { show, find, reads, calls } = await reviews(t);
        show(31);
        reads()[0].respond(review(31, 'A'));
        await settle();
        find(action === 'rate' ? '#cm-rate [type=submit]' : '[data-ctype="WISH"]').click();
        const write = calls('api/player/review/' + action)[0];
        assert.deepEqual(write.body, action === 'rate'
            ? { pageSubject: '31', score: '7', comment: 'A', private: '1' }
            : { pageSubject: '31', type: 'WISH' });
        show(42);
        reads()[1].respond(review(42, 'B'));
        await settle();
        write.respond({ ok: true });
        await settle();
        assert.equal(reads().length, 2);
        assert.equal(find('#cm-rate textarea').value, 'B');
    });
}

test('collection changes preserve the unsaved score, comment and privacy of this subject only', async t => {
    const { win, show, find, reads, calls } = await reviews(t);
    show(31);
    reads()[0].respond(review(31, 'A'));
    await settle();
    find('#cm-rate textarea').value = 'unsaved';
    find('#cm-stars').dispatchEvent(new win.KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
    find('#cm-rate [name=private]').click();
    find('[data-ctype="WISH"]').click();
    calls('api/player/review/collect')[0].respond({ ok: true });
    await settle();
    reads()[1].respond({ ...review(31, 'A'), collection: 'WISH' });
    await settle();
    assert.equal(find('.cm-types .on').dataset.ctype, 'WISH');
    assert.equal(find('#cm-rate textarea').value, 'unsaved');
    assert.equal(find('#cm-rate [name=score]').value, '8');
    assert.equal(find('#cm-rate [name=private]').checked, false);
    show(42);
    reads()[2].respond(review(42, 'B'));
    await settle();
    assert.equal(find('#cm-rate textarea').value, 'B');
    assert.equal(find('#cm-rate [name=score]').value, '7');
    assert.equal(find('#cm-rate [name=private]').checked, true);
});

test('a rejected collection change followed by a timeout allows retry', async t => {
    const { show, find, reads, calls } = await reviews(t);
    show(31);
    reads()[0].respond(review(31, 'A'));
    await settle();
    find('[data-ctype="WISH"]').click();
    calls('api/player/review/collect')[0].respond({ ok: false, message: 'Rejected' });
    await settle();
    reads()[1].reject(new Error('timeout'));
    await settle();
    assert.equal(find('.cm-types .on').dataset.ctype, 'DOING');
    find('[data-ctype="WISH"]').click();
    assert.equal(calls('api/player/review/collect').length, 2);
});

test('saving updates the baseline without discarding changes typed during the save', async t => {
    const { show, find, reads, calls } = await reviews(t);
    show(31);
    reads()[0].respond(review(31, 'A'));
    await settle();
    find('#cm-rate textarea').value = 'saved';
    find('#cm-rate button[type=submit]').click();
    find('#cm-rate textarea').value = 'next draft';
    calls('api/player/review/rate')[0].respond({ ok: true });
    await settle();
    reads()[1].respond(review(31, 'saved'));
    await settle();
    assert.equal(find('#cm-rate textarea').value, 'next draft');
    find('#cm-rate button[type=submit]').click();
    calls('api/player/review/rate')[1].respond({ ok: true });
    await settle();
    reads()[2].respond(review(31, 'confirmed'));
    await settle();
    assert.equal(find('#cm-rate textarea').value, 'confirmed');
});
