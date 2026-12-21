'use strict';
const term = new Terminal({
    fontFamily: 'monospace', fontSize: 12, lineHeight: 1.10, scrollback: 2500,
    cursorBlink: true, cursorStyle: 'bar', allowProposedApi: false,
    theme: {background:'#081017',foreground:'#e5eef6',cursor:'#79e3c3',selectionBackground:'#31566a',
            green:'#79e3c3',cyan:'#85d9f7',blue:'#91baff',red:'#ff8a92',yellow:'#ffda8c'}
});
const fit = new FitAddon.FitAddon();
term.loadAddon(fit);
const display = document.getElementById('display');
term.open(display);
let session = -1;
function send(text) {
    if (session >= 0) AndroidTerminal.input(session,text);
}
term.onData(send);
function measure(){
    if (display.clientWidth < 40 || display.clientHeight < 30) return;
    fit.fit();
    AndroidTerminal.size(term.cols,term.rows);
}
window.addEventListener('resize',measure);
if(window.ResizeObserver)new ResizeObserver(measure).observe(display);
document.querySelectorAll('button').forEach(function(b){
    b.addEventListener('mousedown',function(e){e.preventDefault()});
    b.addEventListener('click',function(){
        const k=b.dataset;
        if(k.size){
            term.options.fontSize=Math.max(8,Math.min(22,term.options.fontSize+Number(k.size)));
            measure();
        } else if (k.arrow) {
            send('\x1b'+(term.modes.applicationCursorKeysMode?'O':'[')+k.arrow);
        } else send(k.text || String.fromCharCode(parseInt(k.hex,16)));
        term.focus();
    });
});
window.startSession=function(id){
    session=id;
    term.reset();
    term.clear();
    measure();
    term.focus();
};
window.endSession=function(id){
    if(id!==session)return;
    session=-1;
    term.write('\x1b[?1049l\x1b[0m\x1b[?25h\r\n\x1b[90mSession closed.\x1b[0m\r\n');
};
window.receive=function(id,encoded){
    if(id!==session)return;
    const data=atob(encoded);
    const bytes=new Uint8Array(data.length);
    for(let i=0;i<data.length;i++)bytes[i]=data.charCodeAt(i);
    term.write(bytes);
};
term.write('\x1b[38;2;121;227;195mAgy CLI\x1b[0m   Interactive agent\r\n\r\nSelect Agy CLI above to start.\r\nUse /model to choose a model.\r\nUse /help for available commands.\r\n\r\nShell opens Bash in the active project.\r\nTry git --version, gh --help or busybox --list.\r\nFiles opens a folder for Agent and Shell.\r\n');
requestAnimationFrame(measure);
