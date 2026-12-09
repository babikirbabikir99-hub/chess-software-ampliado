import { boardAt, colorOf } from "../domain/board.js";
import { isRunning } from "../domain/match-clock.js";

/**
 * @typedef {object} RoomGateway
 * @property {(name: string, options?: {minutes: number, difficulty?: string}) => Promise<object>} create
 * @property {(code: string, name: string) => Promise<object>} join
 * @property {(code: string) => Promise<object>} read
 * @property {(code: string, token: string, ply: number, from: string, to: string, promotion?: string) => Promise<object>} play
 *
 * @typedef {object} SeatStore
 * @property {(code: string) => object | null} get
 * @property {(code: string, seat: object) => void} save
 */

export class RoomSession {
    #gateway;
    #seats;
    #notify;
    #polling = false;
    #room = null;
    #seat = null;
    #selected = null;
    #replay = null;
    #promotion = null;
    #busy = false;
    #online = true;
    #error = "";

    /** @param {RoomGateway} gateway @param {SeatStore} seats */
    constructor(gateway, seats, notify) {
        this.#gateway = gateway;
        this.#seats = seats;
        this.#notify = notify;
    }

    get state() {
        const room = this.#room;
        const ply = this.#replay ?? room?.moves.length ?? 0;
        const playable = room && isRunning(room.status);
        return {
            room, color: this.#seat?.color ?? null,
            board: boardAt(room, ply), ply,
            replaying: this.#replay !== null, selected: this.#selected,
            busy: this.#busy, promotion: this.#promotion, online: this.#online, error: this.#error,
            canPlay: Boolean(playable && room.turn === this.#seat?.color
                && this.#replay === null && this.#online && !this.#busy && !this.#promotion),
        };
    }

    get presenceSeat() {
        if (!this.#room || !this.#seat || this.#room.difficulty) return null;
        return { code: this.#room.code, ...this.#seat };
    }

    async open(action, code, name, options) {
        if (this.#busy) return;
        try {
            this.#start();
            const access = action === "create"
                ? await this.#gateway.create(name, options)
                : action === "join"
                    ? await this.#gateway.join(code, name)
                    : { room: await this.#gateway.read(code) };

            this.#seat = access.seat ?? this.#seats.get(access.room.code);
            if (access.seat) this.#seats.save(access.room.code, access.seat);
            this.#room = access.room;
            this.#online = true;
            this.#replay = null;
            this.#promotion = null;
            this.#selected = null;
        } catch (error) {
            this.#fail(error);
        } finally {
            this.#busy = false;
            this.#emit();
        }
    }

    async synchronize() {
        if (!this.#room || this.#busy || this.#polling) return;
        const previous = this.#room;
        this.#polling = true;
        try {
            const room = await this.#gateway.read(previous.code);
            if (this.#busy || this.#room !== previous) return;
            const reconnected = !this.#online;
            if (reconnected) this.#error = "";
            this.#online = true;
            if (room.moves.length !== previous.moves.length || room.status !== previous.status || reconnected) {
                this.#room = room;
                this.#promotion = null;
                this.#selected = null;
                this.#emit();
            } else {
                previous.clock = room.clock;
            }
        } catch (error) {
            if (!this.#busy && this.#room === previous && this.#error !== error.message) {
                this.#fail(error);
                this.#emit();
            }
        } finally {
            this.#polling = false;
        }
    }

    async select(square, piece) {
        if (!this.state.canPlay) return;
        if (colorOf(piece) === this.#seat.color) {
            this.#selected = this.#selected === square ? null : square;
            this.#emit();
            return;
        }
        if (!this.#selected) return;
        const from = this.#selected;
        const fromIndex = (8 - Number(from[1])) * 8 + "abcdefgh".indexOf(from[0]);
        if (this.state.board[fromIndex].toLowerCase() === "p" && /^[a-h][18]$/.test(square)) {
            this.#promotion = { from, to: square };
            this.#emit();
            return;
        }
        await this.#play(from, square);
    }

    async promote(piece) {
        const pending = this.#promotion;
        if (!pending) return;
        this.#promotion = null;
        if (!piece) {
            this.#emit();
            return;
        }
        await this.#play(pending.from, pending.to, piece);
    }

    async #play(from, to, promotion) {
        try {
            this.#start();
            this.#room = await this.#gateway.play(this.#room.code, this.#seat.token,
                this.#room.moves.length, from, to, promotion);
            this.#selected = null;
        } catch (error) {
            this.#fail(error);
        } finally {
            this.#busy = false;
            this.#emit();
        }
    }

    replay(ply) {
        if (!this.#room || this.#busy || this.#promotion || ply < 0 || ply > this.#room.moves.length) return;
        this.#replay = ply;
        this.#selected = null;
        this.#emit();
    }

    live() {
        this.#replay = null;
        this.#emit();
    }

    #start() {
        this.#busy = true;
        this.#error = "";
        this.#emit();
    }

    #fail(error) {
        this.#error = error.message;
        if (error.offline) this.#online = false;
    }

    #emit() {
        this.#notify(this.state);
    }
}
