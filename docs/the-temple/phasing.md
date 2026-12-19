---
title: "Phasing"
order: 2
published: true
---

Every player is in the same temple world. Phasing gives each player their own Goblin Lab progress and their own merchant stock in it. Both are off by default.

## Goblin Lab

Turn it on with `/ft phasing lab on`. Each player then sees and uses their own Goblin Lab. The temple around it stays shared. The lab exists only in the [Chapter I temple](/mod/forgotten-temple/temple-layout). In a Chapter0 temple the option changes nothing.

- Each player powers and upgrades their own generator, teleporter pads, recipe benches and breach console. The first use of a station shows the cost, such as `Upgrading costs <items>. Use the station again to pay and upgrade.` A second use of the same station within 10 seconds takes the items and upgrades it. A player without the items gets `You need <items>.`
- A station that needs power replies `Power your generator first.` until that player has powered their own generator. A fully upgraded station replies `This station is fully upgraded for you.`
- A player who has not powered their own generator is pushed back in front of the electric fence when they get behind it. Players in Creative mode or with `forgottentemple.admin` are never pushed.
- Crafting at the Goblin bench checks the crafting player's own progress. A refused craft replies `Power your own generator first to craft this.`, `You have not repaired recipe set A yet. Repair it to craft this.` or `Your Goblin bench is below tier <n> for this recipe.`
- Each player repairs the Ancient Gateway once for themselves, after powering their own generator. The first use replies `Repairing the Ancient Gateway costs <items>. Use it again to pay.` A second use within 10 seconds takes the items and replies `You repaired the Ancient Gateway. Use it again to open a breach.` The first player to repair it also repairs the shared block that everyone sees.
- An open breach is shared, so anyone can join a breach another player opened. Its time limit comes from the breach console of the player who opened it. Upgrading your console tells you the result, such as `Breach console level 2: breaches you open last <total> s (<base> + <bonus>).`
- Memories work as in vanilla: recordings at the memory statue go into one pool for the whole server, and that pool sets one memories level for everyone. [PerPlayerMemories](https://github.com/Xytronix/PerPlayerMemories) gives each player their own memories level.
- `/ft phasing lab off` brings back the shared lab as vanilla shows it. Each player's progress stays in `phasing.json` and is back when you turn phasing on again.

Admins check and clear progress with the [phasing commands](/mod/forgotten-temple/commands#other-commands). If the player is online in the temple with crafts queued, the reset also cancels them, and they get `Your queued crafts were cancelled: your lab progress was reset.`

## Merchant stock

Turn it on with `/ft phasing merchant on`. The Kweebec merchant inside the temple then shows each player their own stock, so one player cannot buy out everyone else. Each player's stock restocks on the vanilla schedule of that shop, every 3 in-game days at 06:00 on the default world's clock. The setting applies only to that merchant in the temple world. `/ft phasing merchant off` brings back the one shared vanilla stock. Each player's stock stays in `merchant_stock.json`.
