from pathlib import Path
import json, subprocess, time, socket, urllib.request
from playwright.sync_api import sync_playwright
out=Path("launcher-qa");out.mkdir(exist_ok=True)
with socket.socket() as s:s.bind(("127.0.0.1",0));port=s.getsockname()[1]
import os
server=subprocess.Popen(["node","frontier/server/server.mjs"],env={**os.environ,"PORT":str(port)},stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
url=f"http://127.0.0.1:{port}/"
errors=[]
try:
    for i in range(50):
        try:
            urllib.request.urlopen(url+"api/health",timeout=1);break
        except Exception:time.sleep(.2)
    with sync_playwright() as pw:
        b=pw.chromium.launch(args=["--no-sandbox","--use-gl=angle","--use-angle=swiftshader","--enable-unsafe-swiftshader","--disable-dev-shm-usage"])
        clients=[b.new_context(viewport={"width":900,"height":560},has_touch=True,is_mobile=True,device_scale_factor=1) for _ in range(2)]
        pages=[c.new_page() for c in clients]
        for p in pages:
            p.on("pageerror",lambda e:errors.append(str(e)))
            p.goto(url,wait_until="domcontentloaded",timeout=45000)
            p.wait_for_function("window.VoxelForge?.tests?.length===17",timeout=30000)
            p.click("#continue")
            p.locator(".fr-nav [data-dest=network]").click()
            p.wait_for_function("document.querySelector('#party-server-status').textContent.startsWith('Connected')")
        a,z=pages
        a.click("#party-create")
        a.wait_for_function("!!VoxelForge.party.state?.code")
        code=a.evaluate("VoxelForge.party.state.code")
        z.fill("#party-code",code);z.click("#party-join")
        z.wait_for_function("VoxelForge.party.state?.members.length===2")
        a.wait_for_function("VoxelForge.party.state?.members.length===2")
        a.click("#party-ready");z.click("#party-ready")
        a.wait_for_function("!document.querySelector('#party-start').disabled")
        a.screenshot(path=str(out/"party-lobby.png"),animations="disabled",timeout=30000)
        a.click("#party-start")
        for p in pages:
            p.wait_for_function("VoxelForge.party.arena && VoxelForge.engine.menus.screen==='game'",timeout=150000)
            p.wait_for_function("VoxelForge.party.remote.size===1",timeout=30000)
        a.screenshot(path=str(out/"party-arena.png"),animations="disabled",timeout=30000)
        assert not errors,errors
        (out/"party-report.json").write_text(json.dumps({"two_clients":True,"room":True,"ready":True,"arena":True,"remote_avatar":True,"runtime_errors":errors},indent=2))
        b.close()
finally:
    server.terminate()
    try:server.wait(timeout=5)
    except subprocess.TimeoutExpired:server.kill()
