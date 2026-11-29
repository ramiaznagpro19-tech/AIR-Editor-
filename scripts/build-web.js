// Copie l'application web (index.html) dans www/, le dossier embarqué dans l'APK.
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..');
const out = path.join(root, 'www');
fs.mkdirSync(out, { recursive: true });
fs.copyFileSync(path.join(root, 'index.html'), path.join(out, 'index.html'));
console.log('www/index.html prêt');
