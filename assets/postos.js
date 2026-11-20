
const id = Array.from(crypto.getRandomValues(new Uint8Array(12)), n => n.toString(16).padStart(2, "0")).join("");
const pares = new Map();
const destino = document.querySelector("#destino-p2p");
const mensagem = document.querySelector("#mensagem-p2p");
const estado = document.querySelector("#estado-p2p");
const enviar = document.querySelector("#enviar-p2p");
const avisos = document.querySelector("#avisos-p2p");
const permitidos = Array.from(mensagem.options, o => o.value);

async function servidor(campos = {}) {
    const resposta = await fetch("/rede", {
        method: "POST", headers: {"X-ARca": "posto"},
        body: new URLSearchParams({posto: id, ...campos})
    });
    if (resposta.status === 403) {
        for (const par of pares.values()) fechar(par);
        throw new Error("Sessão encerrada");
    }
    if (!resposta.ok) throw new Error("Posto indisponível");
    return resposta.text();
}

function mostrarPostos() {
    const anterior = destino.value;
    destino.replaceChildren();
    for (const [chave, par] of pares) {
        if (par.canal?.readyState === "open") destino.add(new Option(par.nome, chave));
    }
    if ([...destino.options].some(o => o.value === anterior)) destino.value = anterior;
    enviar.disabled = !destino.length;
    estado.textContent = destino.length ? "Postos conectados: " + destino.length : "Aguardando outro posto na rede.";
}

function fechar(par) {
    if (pares.get(par.chave) !== par) return;
    pares.delete(par.chave);
    par.pc.close();
    mostrarPostos();
}

function usarCanal(par, canal) {
    par.canal = canal;
    canal.onopen = mostrarPostos;
    canal.onclose = () => fechar(par);
    canal.onmessage = evento => {
        if (!permitidos.includes(evento.data)) return;
        const aviso = document.createElement("p");
        aviso.textContent = par.nome + " · " + evento.data;
        avisos.prepend(aviso);
        if (avisos.children.length > 20) avisos.lastElementChild.remove();
    };
}

function conectar(chave, nome) {
    const pc = new RTCPeerConnection({iceServers: []});
    const par = {chave, nome, pc, inicio: Date.now()};
    pares.set(chave, par);
    pc.ondatachannel = evento => usarCanal(par, evento.channel);
    pc.onconnectionstatechange = () => {
        if (pc.connectionState === "failed") fechar(par);
    };

    pc.onicecandidate = evento => {
        if (evento.candidate || pares.get(chave) !== par) return;
        const sinal = btoa(JSON.stringify(pc.localDescription));
        servidor({destino: chave, sinal}).catch(() => fechar(par));
    };
    return par;
}

async function oferecer(chave, nome) {
    const par = conectar(chave, nome);
    usarCanal(par, par.pc.createDataChannel("avisos"));
    await par.pc.setLocalDescription(await par.pc.createOffer());
}

async function receber(chave, sinal, nomes) {
    if (!nomes.has(chave)) return;
    const descricao = JSON.parse(atob(sinal));
    let par = pares.get(chave);
    if (descricao.type === "offer" && chave < id) {
        if (par) fechar(par);
        par = conectar(chave, nomes.get(chave));
        await par.pc.setRemoteDescription(descricao);
        await par.pc.setLocalDescription(await par.pc.createAnswer());
    } else if (descricao.type === "answer" && par?.pc.signalingState === "have-local-offer") {
        await par.pc.setRemoteDescription(descricao);
    }
}

// Refresh peer connections.
async function descobrir() {
    try {
        const linhas = (await servidor()).trim().split("\n").map(l => l.split(" "));
        const nomes = new Map(linhas.filter(l => l[0] === "posto").map(l => [l[1], l[2]]));
        for (const [chave, par] of pares) {
            const expirou = par.canal?.readyState !== "open" && Date.now() - par.inicio > 20000;
            if (!nomes.has(chave) || expirou) fechar(par);
        }
        for (const [tipo, chave, sinal] of linhas) {
            if (tipo === "sinal") await receber(chave, sinal, nomes);
        }
        for (const [chave, nome] of nomes) {
            if (id < chave && !pares.has(chave)) await oferecer(chave, nome);
        }
    } catch {
        estado.textContent = "Reconectando. Se a sessão expirou, entre novamente.";
    } finally {
        setTimeout(descobrir, 1500);
    }
}

enviar.onclick = () => {
    const par = pares.get(destino.value);
    try {
        par.canal.send(mensagem.value);
        estado.textContent = "Aviso enviado para " + par.nome + ".";
    } catch {
        estado.textContent = "Posto desconectado. Aguarde a reconexão.";
    }
};
if (window.RTCPeerConnection) descobrir();
else estado.textContent = "Este navegador não oferece WebRTC.";
