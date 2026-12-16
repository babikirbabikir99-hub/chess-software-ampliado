import assert from "node:assert/strict";
import { once } from "node:events";
import { createServer } from "node:http";
import { text } from "node:stream/consumers";
import { test } from "node:test";
import { HttpRooms } from "../../main/resources/web/adapter/out/http-rooms.js";

const token = "00000000-0000-4000-8000-000000000001";
const at = "2026-03-02T08:18:00Z";
const initial = "rnbqkbnrpppppppp" + ".".repeat(32) + "PPPPPPPPRNBQKBNR";
const room = `ROOM\tABC12345\t${at}\tPLAYING\tWhite\tAna\tPau\t\t60000\t60000\nINITIAL\t${initial}\n`;

async function client(t, handler) {
    const server = createServer(handler).listen(0, "127.0.0.1");
    await once(server, "listening");
    t.after(() => server.close());
    return new HttpRooms(`http://127.0.0.1:${server.address().port}/`);
}

test("recupera el asiento y los relojes de una sala nueva", async t => {
    const api = await client(t, (_, response) => response.writeHead(201).end(`SESSION\t${token}\tWhite\n${room}`));
    const access = await api.create("Ana", { minutes: 1 });
    assert.deepEqual(access.seat, { token, color: "White" });
    assert.equal(access.room.initial, initial);
    assert.equal(access.room.clock.White, 60000);
});

test("envía la sesión y el turno conocido y decodifica el historial", async t => {
    let sent;
    const board = "rnbqkbnrpppppppp" + ".".repeat(20) + "P...........PPPP.PPPRNBQKBNR";
    const api = await client(t, async (request, response) => {
        sent = [request.method, request.url, request.headers.authorization, await text(request)];
        response.end(room.replace("White", "Black") + `MOVE\te2\te4\t${at}\t${board}\t\n`);
    });
    const result = await api.play("ABC12345", token, 0, "e2", "e4");
    assert.deepEqual(sent, ["POST", "/api/rooms/ABC12345/moves", "Bearer " + token, "ply=0&from=e2&to=e4"]);
    assert.deepEqual(result.moves, [{ from: "e2", to: "e4", at, board, promotion: "" }]);
});

test("exige un asiento al unirse a una sala", async t => {
    const api = await client(t, (_, response) => response.end(room));
    await assert.rejects(api.join("ABC12345", "Pau"), /sesión/);
});

for (const [name, body, message] of [
    ["reloj parcial", room.replace("60000", ""), /tiempos/],
    ["tablero truncado", room + `MOVE\te2\te4\t${at}\t....\t\n`, /jugada/],
    ["promoción desconocida", room + `MOVE\ta7\ta8\t${at}\t${initial}\tX\n`, /jugada/],
    ["tablero inicial repetido", room + `INITIAL\t${initial}\n`, /tablero/],
]) {
    test("rechaza " + name, async t => {
        const api = await client(t, (_, response) => response.end(body));
        await assert.rejects(api.read("ABC12345"), message);
    });
}

test("conserva el mensaje del servidor al recibir HTTP 404", async t => {
    const api = await client(t, (_, response) => {
        response.writeHead(404, { "Content-Type": "text/plain; charset=UTF-8" }).end("Sala inexistente.");
    });
    await assert.rejects(api.read("ABC12345"), /Sala inexistente/);
});

test("marca como desconexión una caída de red", async t => {
    const api = await client(t, request => request.destroy());
    await assert.rejects(api.read("ABC12345"), { offline: true });
});
