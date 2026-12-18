"""Executes the installed, verified llama.cpp inference path in a child process."""
import json, sys
from pathlib import Path
APP=Path.home()/".local/share/gpt-offline"
# The parent verifies source hashes. Disable reading its existing bytecode and use
# a new cache namespace selected per process (never modify existing GPT files).
import tempfile
with tempfile.TemporaryDirectory(prefix="gpt-moto-pyc-") as cache:
    sys.pycache_prefix=cache
    sys.dont_write_bytecode=True
    sys.path.insert(0,str(APP))
    import runtime
    request=json.load(sys.stdin)
    prompt=request["prompt"][:4000]
    report=request.get("report")
    if report:
        # Bound and minimize model context; don't feed raw logs or endpoint lists.
        context={key:report[key] for key in ("firmware","profile","packages","settings","findings") if key in report}
        prompt="Explain the observed diagnostic evidence. Identify uncertainty and safe next steps. No commands or credential extraction.\n"+prompt+"\nEvidence:\n"+json.dumps(context)[:4500]
    else:
        prompt="You are the local assistant. Answer the user's request in ordinary text. Do not claim you ran tools or changed settings.\n"+prompt
    schema=runtime.obj(answer=runtime.STR)
    with runtime.active():
        runtime.verify("1.5",True)
        with runtime.Engine(threads=2,ctx=4096) as engine:
            output=json.loads(engine.generate(prompt,schema=schema,limit=550))
        print(json.dumps({"answer":str(output["answer"])}))
