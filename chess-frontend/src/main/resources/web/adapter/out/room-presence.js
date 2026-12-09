/** Mantiene una suscripción por asiento y la repone tras una caída de red. */
export class RoomPresence {
    #url;
    #notify;
    #seat = null;
    #socket = null;
    #retry;
    #paused = false;

    constructor(url, notify) {
        this.#url = url;
        this.#notify = notify;
    }

    watch(seat) {
        if (seat?.code === this.#seat?.code && seat?.token === this.#seat?.token) return;
        this.#reset();
        this.#seat = seat;
        this.#notify(null);
        this.#connect();
    }

    pause() {
        this.#paused = true;
        this.#reset();
        this.#notify(null);
    }

    resume() {
        if (!this.#paused) return;
        this.#paused = false;
        this.#connect();
    }

    #reset() {
        clearTimeout(this.#retry);
        const previous = this.#socket;
        this.#socket = null;
        previous?.close();
    }

    #connect() {
        if (!this.#seat || this.#paused) return;
        const seat = this.#seat;
        const socket = new WebSocket(this.#url);
        this.#socket = socket;
        socket.addEventListener("open", () => {
            if (this.#socket === socket) socket.send(seat.code + " " + seat.token);
        });
        socket.addEventListener("message", event => {
            if (this.#socket !== socket || !/^[01] [01]$/.test(event.data)) return;
            const rivalIndex = seat.color === "White" ? 2 : 0;
            this.#notify(event.data[rivalIndex] === "1");
        });
        socket.addEventListener("close", event => {
            if (this.#socket !== socket) return;
            this.#socket = null;
            this.#notify(null);
            if (event.code !== 1008) this.#retry = setTimeout(() => this.#connect(), 1500);
        });
    }
}
