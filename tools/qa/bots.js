// Headless player bots for the QA / globals tests (mineflayer). Driven over stdin / stdout with JSON lines:
//   in : {"op": "join", "name": "A", "port": 25700} | {"op": "chat", "name": "A", "text": "hi"}
//        {"op": "look", "name": "A", "pos": [x, y, z]} | {"op": "use", "name": "A"} | {"op": "slot", "name": "A", "n": 0}
//        {"op": "quit", "name": "A"} | {"op": "state", "name": "A"} | {"op": "respawn", "name": "A"}
//        {"op": "tree", "name": "A"} (the command graph the server sent) | {"op": "tab", "name": "A", "text": "/orbital "}
//   out: {"ev": "spawn"|"msg"|"actionbar"|"death"|"kicked"|"end"|"sound"|"state"|"error", "name": ..., ...}
// Works against Fabric and Paper 1.21.11 servers in offline mode. Needs `npm install mineflayer` (NODE_PATH).
const mineflayer = require('mineflayer');
const readline = require('readline');
const { Vec3 } = require('vec3');

const bots = {};
const out = (o) => process.stdout.write(JSON.stringify(o) + '\n');

function join(name, host, port) {
  const bot = mineflayer.createBot({ host: host || '127.0.0.1', port, username: name, auth: 'offline',
    version: '1.21.11', checkTimeoutInterval: 120000, hideErrors: false });
  bots[name] = bot;
  bot.once('spawn', () => out({ ev: 'spawn', name }));
  bot._client.on('declare_commands', (packet) => { bot.uwCommandTree = packet; });
  bot.on('messagestr', (text, position) => {
    out({ ev: position === 'game_info' ? 'actionbar' : 'msg', name, text });
  });
  bot.on('actionBar', (msg) => out({ ev: 'actionbar', name, text: msg.toString() }));
  // Paper sends the action bar as its own packet, which mineflayer does not turn into an event
  bot._client.on('action_bar', (p) => out({ ev: 'actionbar', name, text: JSON.stringify(p.text) }));
  bot.on('death', () => out({ ev: 'death', name }));
  bot.on('kicked', (reason) => out({ ev: 'kicked', name, reason: typeof reason === 'string' ? reason : JSON.stringify(reason) }));
  bot.on('end', (reason) => { out({ ev: 'end', name, reason: String(reason) }); delete bots[name]; });
  bot.on('error', (e) => out({ ev: 'error', name, error: String(e) }));
  bot.on('soundEffectHeard', (sound, pos) => out({ ev: 'sound', name, sound: String(sound && sound.name || sound), pos }));
  bot.on('hardcodedSoundEffectHeard', (id, cat, pos) => out({ ev: 'sound', name, sound: 'id:' + id, pos }));
}

function state(name) {
  const b = bots[name];
  if (!b || !b.entity) return out({ ev: 'state', name, online: false });
  const held = b.heldItem ? b.heldItem.name : null;
  out({ ev: 'state', name, online: true, health: b.health, pos: [b.entity.position.x, b.entity.position.y, b.entity.position.z],
    held, yaw: b.entity.yaw, pitch: b.entity.pitch });
}

const rl = readline.createInterface({ input: process.stdin });
rl.on('line', async (line) => {
  let c;
  try { c = JSON.parse(line); } catch (e) { return out({ ev: 'error', error: 'bad json ' + line }); }
  const b = bots[c.name];
  try {
    switch (c.op) {
      case 'join': join(c.name, c.host, c.port); break;
      case 'chat': b.chat(c.text); break;
      case 'look': await b.lookAt(new Vec3(c.pos[0], c.pos[1], c.pos[2]), true); out({ ev: 'looked', name: c.name }); break;
      case 'lookdir': await b.look(c.yaw, c.pitch, true); out({ ev: 'looked', name: c.name }); break;
      case 'use': b.activateItem(c.offhand === true); setTimeout(() => { try { b.deactivateItem(); } catch (e) {} }, 50); out({ ev: 'used', name: c.name }); break;
      case 'hold': { // the use button held down: vanilla sends a use every 4 ticks (0.2 s); c.n uses
        let n = c.n || 10;
        const iv = setInterval(() => {
          try { b.activateItem(false); setTimeout(() => { try { b.deactivateItem(); } catch (e) {} }, 20); } catch (e) {}
          if (--n <= 0) { clearInterval(iv); out({ ev: 'held', name: c.name }); }
        }, c.every || 200);
        break;
      }
      case 'slot': b.setQuickBarSlot(c.n); break;
      case 'quit': b.quit('bye'); break;
      case 'respawn': b.respawn(); break;
      case 'state': state(c.name); break;
      case 'tree': out({ ev: 'tree', name: c.name, tree: b.uwCommandTree || null }); break;
      case 'tab': {
        let m = [];
        try { m = await b.tabComplete(c.text, false, false, c.timeout || 5000); } catch (e) { m = ['<error ' + e + '>']; }
        out({ ev: 'tab', name: c.name, text: c.text, matches: m.map((x) => (typeof x === 'string' ? x : x.match)) });
        break;
      }
      case 'activate_block': { // right click a block (open a barrel / chest)
        const blk = b.blockAt(new Vec3(c.pos[0], c.pos[1], c.pos[2]));
        await b.activateBlock(blk);
        out({ ev: 'activated', name: c.name, block: blk ? blk.name : null });
        break;
      }
      case 'click': { // click a slot of the open window: mode 0 = click, 1 = shift click
        const win = b.currentWindow || b.inventory;
        await b.clickWindow(c.slot, c.button || 0, c.mode || 0);
        out({ ev: 'clicked', name: c.name, slot: c.slot, window: win.type || null });
        break;
      }
      case 'close': if (b.currentWindow) b.closeWindow(b.currentWindow); out({ ev: 'closed', name: c.name }); break;
      case 'exit': Object.values(bots).forEach((x) => x.quit()); setTimeout(() => process.exit(0), 500); break;
      default: out({ ev: 'error', error: 'unknown op ' + c.op });
    }
  } catch (e) {
    out({ ev: 'error', name: c.name, error: String(e) });
  }
});
