/** Original templates transcribed from docs/工业多方块草案.md. No dependency assets are copied. */
import { mkdirSync, writeFileSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { gzipSync, gunzipSync } from 'node:zlib';
import assert from 'node:assert/strict';
import { workshopLayouts } from '../tools/workshop-preview/layouts.mjs';

const destination = fileURLToPath(new URL('../src/main/resources/data/immersive_aeronautics/structure/multiblocks/', import.meta.url));
const materials = {
  W: 'immersiveengineering:treated_wood_horizontal',
  G: 'immersive_aeronautics:reinforced_aviation_glass',
  S: 'immersiveengineering:steel_scaffolding_standard', B: 'immersiveengineering:sheetmetal_iron',
  L: 'immersiveengineering:light_engineering', H: 'immersiveengineering:heavy_engineering',
  R: 'immersiveengineering:rs_engineering', P: 'immersiveengineering:fluid_pipe',
  D: 'immersiveengineering:radiator', C: 'minecraft:cauldron', T: 'immersiveengineering:conveyor_basic',
};
const vehicleMaterials = {
  C: 'immersiveengineering:crate',
  F: 'immersive_aeronautics:aerospace_alloy_fence',
  S: 'immersive_aeronautics:sheetmetal_aerospace_alloy', W: 'immersive_aeronautics:cabin_wall',
  G: 'immersive_aeronautics:reinforced_aviation_glass', E: 'immersive_aeronautics:aviation_engineering',
  R: 'immersive_aeronautics:aviation_rs_engineering', N: 'immersive_aeronautics:engine_block',
  Z: 'immersive_aeronautics:gas_nozzle', T: 'immersive_aeronautics:insulated_tank',
};
const nozzle = ['.SSSS.', 'SZZZZS', 'SZZZZS', 'SZZZZS', 'SZZZZS', '.SSSS.'];
const engine = ['.SSSS.', 'SNNNNS', 'SNNNNS', 'SNNNNS', 'SNNNNS', '.SSSS.'];
const tank = ['.SSSS.', 'STTTTS', 'STTTTS', 'STTTTS', 'STTTTS', '.SSSS.'];
const equipment = ['.SSSS.', 'SEEEES', 'SEEEES', 'SEEEES', 'SEEEES', '.SSSS.'];
// Front is +Z. Put both controls above the doors so the boarding platform stays clear.
const cabinTrigger = ['.SSSS.', 'SWWWWS', 'SW..WS', 'SW..WS', 'SWWWWS', '.SERS.'];
const cabin = ['.SSSS.', 'SWWWWS', 'SW..WS', 'SW..WS', 'SWWWWS', '.SSSS.'];
const upperCabin = ['......', '.WWWW.', '.W..W.', '.W..W.', '.WWWW.', '......'];
const cabinWindow = ['.SSSS.', 'SWGGWS', 'SW..WS', 'SW..WS', 'SWGGWS', '.SSSS.'];
const shoulder = ['......', '.SSSS.', '.SSSS.', '.SSSS.', '.SSSS.', '......'];
const cap = ['......', '......', '..SS..', '..SS..', '......', '......'];

// Two layers of plate form the passage, framed by external fence posts.
// Fore and aft fins leave the two lateral attachment plates clear.
function hullLayer(layer, y) {
  const rows = [...layer];
  if (y === 15 || y === 16) {
    rows[4] = 'SWSSWS';
    rows[5] = '.FSSF.';
  }
  if (y === 15) rows[2] = rows[3] = 'SW..CS';
  if (y === 4 || y === 8) rows[2] = rows[3] = 'ETTTTE';
  const root = y < 4 ? '.S..S.' : y === 4 ? '.F..F.' : '......';
  const tip = y === 0 ? '.S..S.' : y === 1 ? '.F..F.' : '......';
  return [tip, root, ...rows, root, tip];
}

// The unmirrored module sits at x=-4. Both locks face +X and the fuel socket faces -X.
// Mirror at x=9 on the opposite side. The fore/aft fins straddle the axis between x=1,2.
function outriggerLayer(layer, y) {
  const edge = y < 2 ? '.SS.' : y === 2 ? '.FF.' : '....';
  const rows = [...layer];
  if (y === 4 || y === 8) rows[1] = rows[2] = 'STTE';
  return [edge, ...rows, edge];
}
const boosterNozzle = ['.SS.', 'SZZS', 'SZZS', '.SS.'];
const boosterEngine = ['.SS.', 'SNNS', 'SNNS', '.SS.'];
const boosterTank = ['.SS.', 'STTS', 'STTS', '.SS.'];
const boosterEquipment = ['.SS.', 'SEES', 'SEES', '.ER.'];
const boosterNose = ['....', '.SS.', '.SS.', '....'];
const collar = cap.map(row => row.replaceAll('S', 'E'));
const layouts = [
  ...workshopLayouts,
  { name: 'industrial_compressor', layers: [ ['SSSSS', 'SLHLS', 'SSRSS'], ['.PBP.', 'PHHHP', '.PLP.'], ['.DDD.', '.BPL.', '.....'] ], count: 32 },
  { name: 'industrial_heat_exchanger', layers: [
    ['SSSLSSS', 'SSLHLSS', 'SSSRSSS'],
    ['.BPBPB.', 'PDDHDDP', '.BBLBB.'],
    ['.BBBBB.', 'BBPPPBB', '.BBBBB.'],
  ], count: 55 },
  { name: 'spinning_machine', layers: [ ['SLS', 'SSS', 'SRS'], ['BDB', 'PHT', '.L.'], ['DLB', 'PBB', '...'] ], count: 22 },
  { name: 'industrial_loom', layers: [ ['SSSSS', 'SLHLS', 'SSRSS'], ['BLLLB', 'TSHST', 'SLLLS'], ['BSLSB', 'BSSSB', 'SBBBS'] ], count: 45 },
  ...['pe', 'ptfe'].map(lining => ({ name: 'chemical_reactor_' + lining, lining: lining === 'pe' ? 'engineering_plastic' : 'ptfe',
    layers: [ ['SLS', 'SSS', 'SRS'], ['IBI', 'THT', 'ILI'], ['IPI', 'PCP', 'IPI'], ['.B.', 'BPB', '.B.'] ], count: 32 })),
  { name: 'spacecraft', materials: vehicleMaterials, master: [3, 13, 5], masterSymbol: 'E', trigger: [3, 17, 7], triggerSymbol: 'R',
    layers: [ nozzle, engine, engine, tank, tank, tank, tank, tank, tank, tank, tank, tank, tank,
      equipment, cabin, cabin, cabinWindow, cabinTrigger, cabin, cabin, cabinWindow, cabin, cabin,
      upperCabin, upperCabin, shoulder, shoulder, collar, cap, cap, cap, cap ].map(hullLayer) },
  { name: 'booster', materials: vehicleMaterials, master: [2, 9, 3], masterSymbol: 'E', trigger: [2, 9, 4], triggerSymbol: 'R',
    layers: [ boosterNozzle, boosterEngine, ...Array(7).fill(boosterTank), boosterEquipment, boosterNose, boosterNose ].map(outriggerLayer) },
];

// Minimal big-endian NBT writer; tags used by vanilla StructureTemplate only.
const int = value => ({ type: 3, value });
const string = value => ({ type: 8, value });
const list = (type, value) => ({ type: 9, element: type, value });
const compound = value => ({ type: 10, value });
const i32 = value => { const b = Buffer.alloc(4); b.writeInt32BE(value); return b; };
const utf = value => { const bytes = Buffer.from(value, 'utf8'); const length = Buffer.alloc(2); length.writeUInt16BE(bytes.length); return Buffer.concat([length, bytes]); };
function payload(tag) {
  switch (tag.type) {
    case 3: return i32(tag.value);
    case 8: return utf(tag.value);
    case 9: return Buffer.concat([Buffer.from([tag.element]), i32(tag.value.length), ...tag.value.map(value => payload({ type: tag.element, value }))]);
    case 10: return Buffer.concat([...Object.entries(tag.value).map(([name, child]) => Buffer.concat([Buffer.from([child.type]), utf(name), payload(child)])), Buffer.from([0])]);
    default: throw new Error('Unsupported tag ' + tag.type);
  }
}
const ints = values => list(3, values);
function template(layout) {
  const paletteSource = layout.materials ?? materials;
  const size = [layout.layers[0][0].length, layout.layers.length, layout.layers[0].length];
  const palette = [], blocks = [], seen = new Map(), counts = {};
  for (const [y, rows] of layout.layers.entries()) {
    assert.equal(rows.length, size[2]);
    for (const [z, row] of rows.entries()) {
      assert.equal(row.length, size[0]);
      for (const [x, symbol] of [...row].entries()) {
        if (symbol === '.') continue;
        counts[symbol] = (counts[symbol] ?? 0) + 1;
        let state = { Name: string(symbol === 'I' ? 'immersive_aeronautics:' + layout.lining : paletteSource[symbol]) };
        assert(state.Name.value, 'Unknown material ' + symbol);
        if (symbol === 'T' && !layout.materials) state.Properties = compound({ facing: string('east') });
        const key = JSON.stringify(state);
        if (!seen.has(key)) { seen.set(key, palette.length); palette.push(state); }
        blocks.push({ pos: ints([x, y, z]), state: int(seen.get(key)) });
      }
    }
  }
  if (layout.count) assert.equal(blocks.length, layout.count);
  if (layout.master) {
    const [x,y,z] = layout.trigger;
    assert(layout.layers[y].slice(z+1).every(row => row[x] === '.'), 'Redstone face is obstructed');
    const main = layout.name === 'spacecraft';
    assert.deepEqual(size, main ? [6,32,10] : [4,12,6]);
    assert.equal(counts.C ?? 0, main ? 2 : 0);
    assert.equal(counts.F, main ? 12 : 4);
    assert.equal(blocks.length, main ? 804 : 140);
    for (const height of [4,8]) for (const row of layout.layers[height].slice(size[2]/2-1,size[2]/2+1)) {
      assert.equal(row.at(-1), 'E');
      if (main) assert.equal(row[0], 'E');
    }
    if (main) for (const x of [2,3]) {
      assert.equal(layout.layers[1][2][x], 'S');
      assert(layout.layers[1].slice(0,2).every(row => row[x] === '.'), 'Blocked rear fuel pipe');
    } else assert.equal(layout.layers[1][2][0], 'S');
    assert.equal(layout.layers[layout.master[1]][layout.master[2]][layout.master[0]], layout.masterSymbol, 'Master block mismatch in ' + layout.name);
    assert.equal(layout.layers[layout.trigger[1]][layout.trigger[2]][layout.trigger[0]], layout.triggerSymbol, 'Trigger block mismatch in ' + layout.name);
  } else {
    assert.equal(layout.layers[1][Math.floor(size[2] / 2)][Math.floor(size[0] / 2)], 'H', 'Master must be central H at y=1');
    assert.equal(counts.R, 1, 'A single redstone trigger is required');
    if (!layout.name.startsWith('workshop_layout_'))
      assert.equal(layout.layers[0][size[2] - 1][Math.floor(size[0] / 2)], 'R', 'Trigger must be front-center R at y=0');
    if (layout.name==='workshop_layout_settler') { assert.equal(counts.I,4); assert.equal(counts.P,5); }
    else if (layout.name==='workshop_layout_settler_line') {
      assert.deepEqual(size,[9,4,3]);
      assert.equal(blocks.length,89);
      assert.equal(counts.I,10);
      assert.equal(counts.P,6);
      assert.equal(counts.G,3);
    }
    else if (layout.lining) { assert.equal(counts.I, 8); assert.equal(counts.T, 2); }
  }
  const root = compound({ DataVersion: int(3955), author: string('Immersive Aeronautics'), size: ints(size),
    palette: list(10, palette), blocks: list(10, blocks), entities: list(10, []) });
  return { bytes: Buffer.concat([Buffer.from([10]), utf(''), payload(root)]), size, counts, total: blocks.length };
}

const check = process.argv.includes('--check');
if (!check) mkdirSync(destination, { recursive: true });
for (const layout of layouts) {
  if (process.argv.includes('--workshop') && !workshopLayouts.includes(layout)) continue;
  const built = template(layout), path = destination + layout.name + '.nbt';
  if (check) assert.deepEqual(gunzipSync(readFileSync(path)), built.bytes, layout.name + ' is stale or corrupt');
  else writeFileSync(path, gzipSync(built.bytes, { level: 9 }));
  console.log(layout.name + ': ' + built.size.join('x') + ', ' + built.total + ' blocks; ' + JSON.stringify(built.counts) + (check ? ' verified' : ' generated'));
}
