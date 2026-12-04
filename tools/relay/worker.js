export class Relay {
  constructor(state, env) { this.state = state; }
  async fetch(request) {
    if (request.headers.get("Upgrade") !== "websocket") {
      return new Response("Samsa relay OK", { status: 200 });
    }
    const pair = new WebSocketPair();
    const [client, server] = [pair[0], pair[1]];
    this.state.acceptWebSocket(server);
    return new Response(null, { status: 101, webSocket: client });
  }
  async webSocketMessage(ws, message) {
    // простая комната: всем кроме отправителя
    for (const peer of this.state.getWebSockets()) {
      if (peer !== ws) { try { peer.send(message); } catch (e) {} }
    }
  }
  async webSocketClose(ws, code, reason, wasClean) {}
  async webSocketError(ws, error) {}
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/" || url.pathname === "/health") {
      return new Response("samsa-relay v1", { status: 200 });
    }
    if (url.pathname.startsWith("/ws/")) {
      const room = decodeURIComponent(url.pathname.slice(4));
      const id = env.RELAY.idFromName(room);
      return env.RELAY.get(id).fetch(request);
    }
    return new Response("not found", { status: 404 });
  }
};
