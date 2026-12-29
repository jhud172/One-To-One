import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import test from 'node:test';
import vm from 'node:vm';

const source = readFileSync(new URL('../../src/main/resources/static/js/training/workout-focus.js', import.meta.url), 'utf8');

function createPlayer(size = 2, hash = '') {
    function control(hidden = false) {
        return {hidden, events: {}, addEventListener(name, callback) { this.events[name] = callback; },
            setAttribute(key, value) { this[key] = value; }, focus() { this.focused = true; }, scrollIntoView() {}};
    }
    const controls = control(true);
    const fields = {
        '[data-overview]': control(), '[data-focus]': control(), '[data-focus-navigation]': control(true),
        '[data-previous]': control(), '[data-next]': control(), '[data-current-exercise]': control(),
        '[data-session-notice]': control(), '.session-workout__exercise-picker': control()
    };
    const exercises = Array.from({length:size}, (_,i) => ({
        hidden:false, id:'exercise-' + i, draft:null,
        contains(target) { return target === this; },
        querySelector(selector) {
            if (selector === 'h2') return {textContent:this.id};
            return this.draft && selector.includes(this.draft) ? {} : null;
        }
    }));
    const player = {querySelectorAll: () => exercises, querySelector: key => fields[key], dataset:{otherChangesLabel:'Save first'}};
    controls.closest = () => player;
    controls.querySelector = player.querySelector;
    const document = {querySelector: () => controls, getElementById: id => exercises.find(e => e.id === id)};
    const window = control();
    vm.runInNewContext(source, {window, document, location:{hash}});
    return {controls, fields, exercises, click: key => fields['[data-' + key + ']'].events.click()};
}

test('a single exercise needs no mode switch', () => {
    assert.equal(createPlayer(1).controls.hidden, true);
});

test('focus follows an exercise link and restores the same exercise objects in overview', () => {
    const {click, fields, exercises} = createPlayer(3, '#exercise-1');
    const original = exercises.slice();
    click('focus');
    assert.deepEqual(exercises.map(e => e.hidden), [true, false, true]);
    click('next');
    assert.ok(fields['[data-next]'].disabled);
    assert.ok(fields['[data-previous]'].focused);
    click('overview');
    assert.ok(exercises.every((e,i) => e === original[i] && !e.hidden));
});

test('an unsaved set or active recording stays visible when changing exercise', () => {
    for (const draft of ['[data-save-state]', '[data-record-start]', '[data-record-stop]', '[data-record-discard]']) {
        const {click, exercises, fields} = createPlayer();
        exercises[1].draft = draft;
        click('focus');
        click('previous');
        assert.equal(exercises[1].hidden, false);
        assert.equal(fields['[data-session-notice]'].textContent, 'Save first');
        exercises[1].draft = null;
        click('previous');
        assert.equal(exercises[1].hidden, true);
        assert.equal(fields['[data-session-notice]'].textContent, '');
    }
});
