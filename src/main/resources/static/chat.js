const el = id => document.getElementById(id);
const endpoint = new URL('stomp', document.baseURI);
endpoint.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
const client = new StompJs.Client({
    brokerURL: endpoint.href,
    reconnectDelay: 3000,
    heartbeatStrategy: StompJs.TickerStrategy.Worker,
    debug: message => console.log('[STOMP]', message)
});

function addLine(text) {
    const item = document.createElement('li');
    item.textContent = text;
    el('history').append(item);
}

function display(frame) {
    const { sender, recipient, text } = JSON.parse(frame.body);
    const from = sender === el('identity').value ? '我' : sender;
    const label = recipient ? (from === '我' ? '私聊给 ' + recipient : '私聊') : '群聊';
    addLine('[' + label + '] ' + from + '：' + text);
}

client.onConnect = () => {
    let pending = 3;
    function ready() {
        if (--pending === 0 && el('identity').value) {
            el('send').disabled = false;
            el('status').textContent = '已连接';
        }
    }
    for (const [destination, handler] of [
        ['/topic/chat', display], ['/user/queue/private', display],
        ['/user/topic/errors', frame => addLine(frame.body)]
    ]) {
        const receipt = 'sub-' + destination;
        client.watchForReceipt(receipt, ready);
        client.subscribe(destination, handler, { receipt });
    }
    client.subscribe('/app/identity', frame => {
        el('identity').value = frame.body;
        if (pending === 0) {
            el('send').disabled = false;
            el('status').textContent = '已连接';
        }
    });
};
client.onWebSocketClose = () => {
    el('identity').value = '';
    el('send').disabled = true;
    el('status').textContent = '连接已断开，正在重连…';
};
el('mode').onchange = () => {
    el('address').hidden = el('mode').value !== 'private';
    el('recipient').required = !el('address').hidden;
};
el('chat').onsubmit = event => {
    event.preventDefault();
    const text = el('message').value;
    if (!text.trim() || !client.connected) return;
    client.publish({
        destination: '/app/chat.' + el('mode').value,
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ text, recipient: el('recipient').value.trim() })
    });
    el('message').value = '';
};
client.activate();
