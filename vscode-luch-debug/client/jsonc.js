'use strict';
const { parse, modify, applyEdits } = require('jsonc-parser');
const { isDeepStrictEqual } = require('node:util');

function read(text) {
    const errors = [];
    const data = parse(text, errors, { allowTrailingComma: true });
    if (errors.length || !data || !Array.isArray(data.configurations)) {
        throw new Error('Invalid launch.json. Correct its diagnostics before saving profiles.');
    }
    return data.configurations;
}

function change(text, index, before, after) {
    const profiles = read(text);
    if (before !== undefined && !isDeepStrictEqual(profiles[index], before)) {
        throw new Error('This profile changed on disk. Reopen it before saving.');
    }
    if (after && (after.type !== 'luch' || !['attach', 'launch'].includes(after.request) ||
        typeof after.name !== 'string' || !after.name.trim())) throw new Error('Invalid Luch profile.');
    if (after && profiles.some((p, n) => p.name === after.name && (before === undefined || n !== index))) {
        throw new Error('Choose a unique profile name within this folder.');
    }
    const options = { formattingOptions: { insertSpaces: !/^\t/m.test(text),
        tabSize: text.match(/\n( +)"/)?.[1].length || 4, eol: text.includes('\r\n') ? '\r\n' : '\n' } };
    const set = (path, value) => { text = applyEdits(text, modify(text, path, value, options)); };
    function diff(path, old, next) {
        if (isDeepStrictEqual(old, next)) return;
        if (Array.isArray(old) && Array.isArray(next)) {
            for (let i=0; i<Math.min(old.length,next.length); i++) diff([...path,i],old[i],next[i]);
            for (let i=old.length-1; i>=next.length; i--) set([...path,i],undefined);
            for (let i=old.length; i<next.length; i++) set([...path,-1],next[i]);
        } else if ([old, next].every(v => v && typeof v === 'object' && !Array.isArray(v))) {
            for (const key of new Set([...Object.keys(old), ...Object.keys(next)])) {
                diff([...path, key], old[key], next[key]);
            }
        } else set(path, next);
    }
    if (before === undefined) set(['configurations', -1], after);
    else diff(['configurations', index], before, after);
    return text;
}
module.exports = { read, change };
