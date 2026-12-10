'use strict';
const v = require('vscode');
const crypto = require('node:crypto');

function page(web, media, kind, scripts) {
    const nonce = crypto.randomBytes(16).toString('hex');
    const asset = name => web.asWebviewUri(v.Uri.joinPath(media, name));
    const tags = scripts.map(name => '<script nonce="'+nonce+'" src="'+asset(name)+'"></script>').join('');
    return '<!doctype html><html lang="en"><head><meta charset="utf-8">'+
        '<meta name="viewport" content="width=device-width, initial-scale=1">'+
        '<meta http-equiv="Content-Security-Policy" content="default-src \'none\'; style-src '+web.cspSource+'; script-src \'nonce-'+nonce+'\'">'+
        '<link rel="stylesheet" href="'+asset('debug.css')+'"></head><body><main class="'+kind+'"></main>'+tags+'</body></html>';
}
module.exports={page};
