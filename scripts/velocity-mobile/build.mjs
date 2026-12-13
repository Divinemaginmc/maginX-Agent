// node build.mjs /path/to/node_modules/node-forge /path/to/Velocity.html
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
const [, , dir, output] = process.argv;
const read = name => readFileSync(join(dir, name), 'utf8');
if (JSON.parse(read('package.json')).version !== '1.4.4') throw Error('Use node-forge 1.4.4');
const lib = read('dist/forge.min.js').split('//# sourceMappingURL=')[0];
if (/<\/script/i.test(lib)) throw Error('Unexpected script end');
const license = read('LICENSE').split('GNU GENERAL PUBLIC LICENSE')[0];
const template = readFileSync(new URL('template.html', import.meta.url), 'utf8');
const orb = readFileSync(new URL('../../app/src/main/res/drawable-nodpi/maginx_orb.webp',import.meta.url));
writeFileSync(output, template.replace('ORB_DATA', orb.toString('base64'))
  .replace('/* FORGE */', () => `/*\n${license}\n*/\n${lib}`));
