const boardPattern = /^[prnbqk.]{64}$/i;
const squarePattern = /^[a-h][1-8]$/;
const colors = ["White", "Black"];

function decode(text) {
    const room = { moves: [] };
    let seat;
    for (const line of text.split(/\r?\n/)) {
        const [type, ...fields] = line.split("\t");
        switch (type) {
            case "SESSION": {
                const [token, color] = fields;
                if (seat || !token || !colors.includes(color)) {
                    throw new Error("El servidor devolvió una sesión inválida.");
                }
                seat = { token, color };
                break;
            }
            case "ROOM": {
                const [code, createdAt, status, turn, white, black, difficulty, whiteMs, blackMs] = fields;
                if (room.code || !code || !status || !colors.includes(turn) || !white || Number.isNaN(Date.parse(createdAt))) {
                    throw new Error("El servidor devolvió una sala inválida.");
                }
                Object.assign(room, { code, createdAt, status, turn, white, black, difficulty });
                if (whiteMs || blackMs) {
                    if (![whiteMs, blackMs].every(ms => /^\d+$/.test(ms) && Number.isSafeInteger(Number(ms)))) {
                        throw new Error("El servidor devolvió tiempos de juego inválidos.");
                    }
                    room.clock = { White: Number(whiteMs), Black: Number(blackMs), receivedAt: performance.now() };
                }
                break;
            }
            case "INITIAL":
                if (room.initial || !boardPattern.test(fields[0])) {
                    throw new Error("El servidor devolvió un tablero inicial inválido.");
                }
                [room.initial] = fields;
                break;
            case "MOVE": {
                const [from, to, at, board, promotion] = fields;
                if (!squarePattern.test(from) || !squarePattern.test(to) || Number.isNaN(Date.parse(at))
                        || !boardPattern.test(board) || (promotion && !/^[QRBN]$/.test(promotion))) {
                    throw new Error("El servidor devolvió una jugada inválida.");
                }
                room.moves.push({ from, to, at, board, promotion });
                break;
            }
            case "":
                break;
            default:
                throw new Error("El servidor devolvió un registro desconocido.");
        }
    }
    if (!room.code || !room.initial) {
        throw new Error("El servidor devolvió una partida incompleta.");
    }
    return { room, seat };
}

export class HttpRooms {
    constructor(baseUrl) {
        this.url = baseUrl.replace(/\/$/, "") + "/api/rooms";
    }

    create(name, { minutes = 0, difficulty } = {}) {
        const fields = { name, minutes };
        if (difficulty) fields.difficulty = difficulty;
        return this.#access("", fields);
    }

    join(code, name) {
        return this.#access("/" + encodeURIComponent(code) + "/join", { name });
    }

    async #access(path, fields) {
        const access = await this.#request(path, fields);
        if (!access.seat) throw new Error("El servidor omitió la sesión del jugador.");
        return access;
    }

    async read(code) {
        const result = await this.#request("/" + encodeURIComponent(code));
        return result.room;
    }

    async play(code, token, ply, from, to, promotion) {
        const fields = { ply, from, to };
        if (promotion) fields.promotion = promotion;
        const result = await this.#request("/" + encodeURIComponent(code) + "/moves", fields, token);
        return result.room;
    }

    async #request(path, fields, token) {
        const options = { signal: AbortSignal.timeout(6000) };
        if (fields) {
            options.method = "POST";
            options.body = new URLSearchParams(fields);
        }
        if (token) options.headers = { Authorization: "Bearer " + token };

        let response, body;
        try {
            response = await fetch(this.url + path, options);
            body = await response.text();
        } catch {
            const error = new Error("No hay conexión con el servidor. Se volverá a intentar al consultar la sala.");
            error.offline = true;
            throw error;
        }
        if (!response.ok) {
            const message = response.headers.get("Content-Type")?.startsWith("text/plain") && body.trim();
            throw new Error(message || `El servidor devolvió un error HTTP ${response.status}.`);
        }
        return decode(body);
    }
}
