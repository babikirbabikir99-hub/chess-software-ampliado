import { RoomSession } from "./application/room-session.js";
import { HttpRooms } from "./adapter/out/http-rooms.js";
import { BrowserSeats } from "./adapter/out/browser-seats.js";
import { bindTheme } from "./adapter/out/browser-theme.js";
import { RoomPresence } from "./adapter/out/room-presence.js";
import { DomView } from "./adapter/in/dom-view.js";

bindTheme(document.getElementById("dark-mode"));
const view = new DomView();
try {
    const [config, presenceConfig] = await Promise.all([fetch("/config"), fetch("/presence-config")]);
    if (!config.ok) throw new Error("No se pudo leer la configuración del frontend.");
    if (!presenceConfig.ok) throw new Error("No se pudo leer la configuración de presencia.");
    const gateway = new HttpRooms((await config.text()).trim());
    const indicator = document.getElementById("rival-connection");
    let rivalOnline = null;
    const renderPresence = state => {
        const humanRoom = state.room && !state.room.difficulty && state.room.black && state.color;
        indicator.hidden = !humanRoom;
        if (!humanRoom) return;
        const label = rivalOnline === null ? "Comprobando conexión del rival…"
            : rivalOnline ? "Rival conectado" : "Rival desconectado";
        if (indicator.textContent !== label) indicator.textContent = label;
    };
    const presence = new RoomPresence((await presenceConfig.text()).trim(), online => {
        rivalOnline = online;
        renderPresence(session.state);
    });
    const session = new RoomSession(gateway, new BrowserSeats(), state => {
        view.render(state);
        presence.watch(session.presenceSeat);
        renderPresence(state);
    });
    window.addEventListener("pagehide", () => presence.pause());
    window.addEventListener("pageshow", () => presence.resume());
    view.bind(session);
    view.render(session.state);

    const room = new URL(location.href).searchParams.get("sala");
    if (room) await session.open("watch", room.trim().toUpperCase());
    window.setInterval(() => session.synchronize(), 1500);
    window.setInterval(() => view.renderClocks(session.state), 200);
} catch (error) {
    const message = document.getElementById("error");
    message.textContent = error.message;
    message.hidden = false;
}
