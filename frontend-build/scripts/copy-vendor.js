// Copia Cytoscape.js desde node_modules a los recursos servidos por Quarkus (no se usa CDN).
const fs = require('fs');
const path = require('path');

const src = path.join(__dirname, '..', 'node_modules', 'cytoscape', 'dist', 'cytoscape.min.js');
const destDir = path.join(__dirname, '..', '..', 'app-core', 'src', 'main', 'resources', 'META-INF', 'resources', 'vendor');
fs.mkdirSync(destDir, { recursive: true });
fs.copyFileSync(src, path.join(destDir, 'cytoscape.min.js'));
console.log('cytoscape.min.js copiado a', destDir);
