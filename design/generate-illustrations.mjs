import { readFile, writeFile, mkdir } from 'node:fs/promises';

// Colours the line drawings in design/illustrations and builds the street tiles used by the Web
// scenery. Paths follow this module, so generation works from the root or frontend/.
const root = new URL('../', import.meta.url);
const check = process.argv.includes('--check');
if (process.argv.slice(2).some((arg) => arg !== '--check')) throw new Error('Usage: node design/generate-illustrations.mjs [--check]');

const { palettes, distance, drawings } = JSON.parse(await readFile(new URL('illustration-colors.json', import.meta.url), 'utf8'));
const OUTPUT_DIR = 'frontend/src/assets/scenery/';
const NUMBER = '-?(?:\\d+\\.?\\d*|\\.\\d+)';
const FIRST_POINT = new RegExp(`^[\\s,]*(${NUMBER})[\\s,]*(${NUMBER})([\\s\\S]*)$`);

// Splits every path into closed subpaths with absolute start points. Index 0 is the outer contour;
// the others are the regions enclosed by the linework, in source order.
function readRegions(svg, name) {
  const regions = [];
  for (const [, d] of svg.matchAll(/<path[^>]* d="([^"]*)"/g)) {
    let startX = 0;
    let startY = 0;
    for (const subpath of d.match(/[Mm][^Mm]*/g)) {
      const point = FIRST_POINT.exec(subpath.slice(1));
      if (!point || !/[Zz]\s*$/.test(subpath)) throw new Error(`${name}: expected closed subpaths`);
      const relative = subpath[0] === 'm';
      startX = Number(point[1]) + (relative ? startX : 0);
      startY = Number(point[2]) + (relative ? startY : 0);
      const rest = point[3].replace(/^[\s,]+/, '');
      // Points that follow a moveto are implicit linetos of the same kind.
      const lineto = /^[-.\d]/.test(rest) ? (relative ? 'l' : 'L') : '';
      regions.push(`M${startX},${startY}${lineto}${rest.trim()}`);
    }
  }
  return regions;
}

const expandRanges = (ranges) => ranges.split(',').flatMap((range) => {
  const [first, last = first] = range.split('-').map(Number);
  return Array.from({ length: last - first + 1 }, (_, offset) => first + offset);
});

async function readDrawing(name) {
  const svg = await readFile(new URL(`illustrations/${name}.svg`, import.meta.url), 'utf8');
  const regions = readRegions(svg, name);
  const { trap, outline, layers, details = [] } = drawings[name];
  const painted = layers.flatMap(([, ranges]) => expandRanges(ranges)).sort((a, b) => a - b);
  if (painted.length !== regions.length - 1 || painted.some((region, index) => region !== index + 1)) {
    throw new Error(`${name}: every enclosed region needs exactly one colour role`);
  }
  const [, , width, height] = svg.match(/viewBox="([^"]+)"/)[1].split(' ').map(Number);
  return {
    name, width, height, trap, outline, details,
    contour: regions[0],
    layers: layers.map(([role, ranges]) => ({ role, d: expandRanges(ranges).map((region) => regions[region]).join('') })),
  };
}

// The same-colour stroke ("trap") grows each region over the linework, which thins the outline.
const paint = (drawing, colorOf) => [
  `<path fill="${colorOf(drawing.outline)}" d="${drawing.contour}"/>`,
  `<g stroke-width="${drawing.trap}" stroke-linejoin="round">`,
  ...drawing.layers.map(({ role, d }) => `<path fill="${colorOf(role)}" stroke="${colorOf(role)}" d="${d}"/>`),
  '</g>',
  // Shapes that are not in the line drawing, for example the leaves of the fourth qilou shop door.
  ...drawing.details.map(([role, d]) => `<path fill="${colorOf(role)}" d="${d}"/>`),
].join('');

const paletteColor = (theme) => (role) => {
  const color = palettes[theme][role];
  if (!/^#[0-9A-F]{6}$/.test(color ?? '')) throw new Error(`palettes.${theme}.${role}: expected uppercase #RRGGBB`);
  return color;
};
const document = (width, height, body) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${width} ${height}" width="${width}" height="${height}" aria-hidden="true">${body}</svg>\n`;

// One seamless tile of three qilou blocks. The wall colours rotate so neighbours differ.
const BLOCK_STEP = 760;
const WALL_ROTATIONS = [[1, 2, 3, 4], [3, 4, 1, 2], [2, 1, 4, 3]];
function streetTile(qilou, theme) {
  const color = paletteColor(theme);
  const wallAware = (role) => (role.startsWith('wall-') ? `var(--${role})` : color(role));
  const block = (rotation, x) => {
    const walls = WALL_ROTATIONS[rotation].map((wall, index) => `--wall-${index + 1}:${color(`wall-${wall}`)}`).join(';');
    return `<use href="#block" x="${x}" style="${walls}"/>`;
  };
  // Blocks overlap by one pillar, so the last and first blocks are repeated across the seam.
  const blocks = [block(2, -BLOCK_STEP), block(0, 0), block(1, BLOCK_STEP), block(2, 2 * BLOCK_STEP), block(0, 3 * BLOCK_STEP)];
  return document(3 * BLOCK_STEP, qilou.height, `<defs><g id="block">${paint(qilou, wallAware)}</g></defs>${blocks.join('')}`);
}

const byName = Object.fromEntries(await Promise.all(Object.keys(drawings).map(async (name) => [name, await readDrawing(name)])));
const outputs = new Map();
const emit = (file, contents) => outputs.set(`${OUTPUT_DIR}${file}.svg`, contents);
for (const theme of Object.keys(palettes)) {
  emit(`street-${theme}`, streetTile(byName.qilou, theme));
  for (const name of ['tower', 'rams']) {
    const { fill, line } = distance[theme][name];
    emit(`${name}-far-${theme}`, document(byName[name].width, byName[name].height, paint(byName[name], (role) => (role === byName[name].outline ? line : fill))));
  }
}
for (const [name, drawing] of Object.entries(byName)) {
  for (const theme of name === 'chenjiaci' ? ['day', 'dusk', 'night'] : ['day', 'night']) {
    emit(`${name}-${theme}`, document(drawing.width, drawing.height, paint(drawing, paletteColor(theme))));
  }
}

// One seamless street tile as plain linework, used as a CSS mask on solid surfaces.
const qilouLines = [...(await readFile(new URL('illustrations/qilou.svg', import.meta.url), 'utf8')).matchAll(/<path[^>]*>/g)].join('');
emit('street-line', document(BLOCK_STEP, byName.qilou.height, `<defs><g id="block">${qilouLines}</g></defs><use href="#block" x="${-BLOCK_STEP}"/><use href="#block"/>`));

// The avatar of someone who has not uploaded one: the lion on a warm ground, safe for a round crop.
const { lion } = byName;
const lionScale = 540 / lion.height;
emit('avatar-default', document(800, 800, `<path fill="${paletteColor('day')('wall-1')}" d="M0 0h800v800H0z"/><g transform="translate(${Math.round((800 - lion.width * lionScale) / 2)} 130) scale(${lionScale.toFixed(4)})">${paint(lion, paletteColor('day'))}</g>`));

let drift = false;
for (const [path, contents] of outputs) {
  const file = new URL(path, root);
  if (check) {
    const current = await readFile(file, 'utf8').catch((error) => { if (error.code === 'ENOENT') return null; throw error; });
    if (current !== contents) { console.error(`Generated illustration drift: ${path}`); drift = true; }
  } else {
    await mkdir(new URL('./', file), { recursive: true });
    await writeFile(file, contents, 'utf8');
  }
}
if (drift) process.exitCode = 1;
else console.log(check ? 'Generated illustrations are current.' : `Generated ${outputs.size} illustrations for the Web scenery.`);
