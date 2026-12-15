#!/usr/bin/env python3
"""Rebuild and verify the frozen six-run Rust caller-parity oracle inventory."""
import hashlib
import json
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
FIXTURES = Path(os.environ.get(
    "GHOSTLOCK_CALLER_PARITY_FIXTURES",
    "/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures",
)).expanduser()
ORACLE = FIXTURES / "caller-parity-oracle"
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("caller-parity-oracle-inventory.jsonl")
ROUTES = {
    "route.select_stack.waiter_shift", "route.tcp_zerocopy.compact_waiter",
    "route.multicast_waiter.waiter_off", "route.multicast_waiter.buffer_size",
    "route.multicast_waiter.task_offset", "route.multicast_waiter.lock_offset",
    "route.multicast_waiter.compact_waiter",
}

def sha(data): return hashlib.sha256(data).hexdigest()

def state(value):
    if value is None: return "NULL"
    if isinstance(value, (int, float)) and value == 0: return "ZERO"
    return "VALUE"

def leaves(value, prefix=""):
    if isinstance(value, dict):
        for key in sorted(value):
            path = f"{prefix}.{key}" if prefix else key
            yield from leaves(value[key], path)
    else:
        yield prefix, value

def parse_conf(text):
    stack, values = [], {}
    for line in text.splitlines():
        s = line.strip()
        if not s or s.startswith("#"): continue
        if s == "}":
            if stack: stack.pop()
            continue
        if s.endswith("{"):
            stack.append(s[:-1].strip()); continue
        m = re.match(r"([^=]+?)\s*=\s*(.*?)\s*$", s)
        if not m: continue
        key, raw = m.groups()
        path = ".".join(stack + [key.strip()])
        if raw == "null": value = None
        elif raw.startswith('"') and raw.endswith('"'): value = raw[1:-1]
        else:
            try: value = int(raw, 0)
            except ValueError: value = raw
        values[path] = value
    return values

def raw_lines(path, image, mode, stream, records):
    data = path.read_bytes()
    lines = data.decode("utf-8").splitlines()
    for i, raw in enumerate(lines, 1):
        m = re.match(r"\s*([^ ](?:.*?))\s{2,}(.*?)\s*$", raw)
        records.append({"image":image,"mode":mode,"stream":stream,"kind":"line",
          "line":i,"line_sha256":sha(raw.encode()),"raw":raw,
          "meaning":{"label":m.group(1).strip(),"value":m.group(2).strip()} if m else None})
    return data, len(lines)

records=[]
sources={}
for image in ("a301", "issue798"):
  for mode in ("json", "conf", "analysis"):
    for stream in ("stdout", "stderr"):
      path=ORACLE/f"{image}-{mode}.{stream}"
      if not path.exists(): raise SystemExit(f"missing frozen source: {path}")
      data=path.read_bytes()
      sources[path.name]={"sha256":sha(data),"bytes":len(data),"lines":len(data.decode().splitlines())}
      if mode == "json" and stream == "stdout":
        parsed=json.loads(data)
        output=dict(leaves(parsed))
        universe=set(output)
        # Null/omitted are distinct. Union makes image-specific omissions explicit.
        for other in ("a301", "issue798"):
          other_path=ORACLE/f"{other}-json.stdout"
          universe.update(dict(leaves(json.loads(other_path.read_text()))))
        for key in sorted(universe):
          val=output.get(key, "__OMITTED__")
          records.append({"image":image,"mode":"json","kind":"field","path":key,
            "presence":"OMITTED" if val=="__OMITTED__" else state(val),
            "value":None if val=="__OMITTED__" else val})
      elif mode == "conf" and stream == "stdout":
        parsed=parse_conf(data.decode())
        universe=set(parsed)|ROUTES
        for key in sorted(universe):
          val=parsed.get(key,"__OMITTED__")
          records.append({"image":image,"mode":"conf","kind":"field","path":key,
            "presence":"OMITTED" if val=="__OMITTED__" else state(val),
            "value":None if val=="__OMITTED__" else val})
      else:
        _, count=raw_lines(path,image,mode,stream,records)
        if count != sources[path.name]["lines"]: raise SystemExit(f"line count drift: {path}")

# The expanded matrix contains the six automatic runs plus all six image/route
# combinations, and deliberately records each invocation separately.
expanded=FIXTURES / "caller-parity-oracle-expanded"
for image in ("a301", "issue798"):
  for mode in ("analysis", "json", "select_stack-conf", "tcp_zerocopy-conf", "multicast_waiter-conf"):
    prefix=f"{image}-{mode}"
    for stream in ("stdout", "stderr"):
      path=expanded/f"{prefix}.{stream}"
      if not path.exists(): raise SystemExit(f"missing expanded oracle source: {path}")
      data=path.read_bytes(); key=f"expanded/{path.name}"
      sources[key]={"sha256":sha(data),"bytes":len(data),"lines":len(data.decode().splitlines())}
      if stream == "stderr":
        _, count=raw_lines(path,image,mode,"expanded-stderr",records)
        if count != sources[key]["lines"]: raise SystemExit(f"line count drift: {path}")
      elif mode == "analysis":
        _, count=raw_lines(path,image,mode,"expanded-analysis-stdout",records)
        if count != sources[key]["lines"]: raise SystemExit(f"line count drift: {path}")
      elif mode == "json":
        for key_path,value in leaves(json.loads(data)):
          records.append({"image":image,"mode":"json","invocation":"expanded-auto","kind":"field","path":key_path,"presence":state(value),"value":value})
      else:
        route=mode.removesuffix("-conf")
        parsed=parse_conf(data.decode())
        universe=set(parsed)|ROUTES
        for key_path in sorted(universe):
          value=parsed.get(key_path,"__OMITTED__")
          records.append({"image":image,"mode":"conf","invocation":"expanded-forced-route","forced_route":route,"kind":"field","path":key_path,"presence":"OMITTED" if value=="__OMITTED__" else state(value),"value":None if value=="__OMITTED__" else value})
    command=expanded/f"{prefix}.command.txt"
    if not command.exists(): raise SystemExit(f"missing expanded command record: {command}")
    data=command.read_bytes(); sources[f"expanded/{command.name}"]={"sha256":sha(data),"bytes":len(data),"lines":len(data.decode().splitlines())}
    records.append({"image":image,"mode":mode,"kind":"command","command":data.decode().strip(),"sha256":sha(data)})

counts={kind:sum(r.get("kind")==kind for r in records) for kind in ("field", "line", "command")}
json_rows=sum(r.get("kind")=="field" and r.get("mode")=="json" for r in records)
conf_rows=sum(r.get("kind")=="field" and r.get("mode")=="conf" for r in records)
if (len(sources),json_rows,conf_rows,counts["line"],counts["command"],len(records)) != (42,194,448,177,10,829):
    raise SystemExit(f"oracle completeness count mismatch: sources={len(sources)} json={json_rows} conf={conf_rows} lines={counts['line']} commands={counts['command']} rows={len(records)}")

header={"kind":"header","format":"caller-parity-oracle-inventory-v1",
 "source_root":"$GHOSTLOCK_CALLER_PARITY_FIXTURES/caller-parity-oracle","sources":sources,
 "source_file_count":len(sources),"route_field_universe":sorted(ROUTES),
 "notes":["Analysis and stderr retain every physical line with 1-based index and SHA-256 of exact line bytes.",
 "Transient unlogged variables are not claimed as observed; cover their branches through explicit branch-outcome tests."]}
OUT.parent.mkdir(parents=True,exist_ok=True)
OUT.write_text(json.dumps(header,sort_keys=True)+"\n"+"".join(json.dumps(r,sort_keys=True,ensure_ascii=False)+"\n" for r in records))
print(json.dumps({"inventory":str(OUT),"source_files":len(sources),
 "json_field_rows":json_rows,
 "conf_field_rows":conf_rows,
 "line_rows":counts["line"],
 "row_count":len(records),"source_sha256":{k:v["sha256"] for k,v in sources.items()}},indent=2))

# Later exact-image samples use a separate ledger so their coverage cannot
# silently alter the frozen A301SO/#798 historical denominator above.
additional_specs = {
  "mondrian-5.10.252": {
    "root": FIXTURES / "mondrian-5.10.252",
    "image": "boot_b.img",
    "manifest": "manifest.txt",
    "json": "json.stdout",
    "analysis": "analysis.stdout",
    "stderr": ["json.stderr", "analysis.stderr", "select_stack.stderr", "tcp_zerocopy.stderr", "multicast_waiter.stderr"],
    "forced": {route: f"{route}.stdout" for route in ("select_stack", "tcp_zerocopy", "multicast_waiter")},
  },
  "houji-os3.0.6.0-WNCMIXM": {
    "root": FIXTURES / "houji-os3.0.6.0-WNCMIXM",
    "image": "boot.img",
    "provenance": ["boot.sha256.before-kse.txt", "boot.sha256.after-kse.txt", "kse-public-analyzer-smoke.txt",
      "manifest.json", "manifest.sha256", "commands.txt", "KsePublicAnalyzerSmoke.java", "release-strings.txt"],
    "json": "rust.json",
    "analysis": "rust-analysis.stdout.txt",
    "stderr": ["rust-analysis.stderr.txt", "rust-json.stderr.txt", "rust-select_stack.stderr.txt",
      "rust-tcp_zerocopy.stderr.txt", "rust-multicast_waiter.stderr.txt"],
    "forced": {route: f"rust-{route}.conf" for route in ("select_stack", "tcp_zerocopy", "multicast_waiter")},
  },
  "dada-os3.0.307.0-WOCCNXM": {
    "root": FIXTURES / "dada-os3.0.307.0-WOCCNXM",
    "image": "boot.img",
    "provenance": ["rust-run-manifest.txt"],
    "json": "rust-json.stdout",
    "analysis": "rust-analysis.stdout",
    "stderr": ["rust-json.stderr", "rust-analysis.stderr", "rust-select_stack.stderr",
      "rust-tcp_zerocopy.stderr", "rust-multicast_waiter.stderr"],
    "forced": {route: f"rust-{route}.conf" for route in ("select_stack", "tcp_zerocopy", "multicast_waiter")},
    "commands_file": "rust-run-manifest.txt",
    "additional_commands_file": "rust-extra-route-manifest.txt",
    "command_pattern": re.compile(r"^  (.+)$"),
  },
  "muyu-os3.0.302.0-WOYCNXM": {
    "root": FIXTURES / "muyu-os3.0.302.0-WOYCNXM/rust-extractor-oracle",
    "image": None,
    "provenance": ["manifest.txt", "SHA256SUMS"],
    "json": "json.stdout",
    "analysis": "analysis.stdout",
    "stderr": ["json.stderr", "analysis.stderr", "auto-conf.stderr", "tcp_zerocopy-conf.stderr",
      "select_stack-conf.stderr", "multicast_waiter-conf.stderr"],
    "forced": {route: f"{route}-conf.stdout" for route in ("select_stack", "tcp_zerocopy", "multicast_waiter")},
    "commands_file": "manifest.txt",
    "additional_commands_file": "extra-route-manifest.txt",
  },
}
additional_records=[]
additional_sources={}
for image, spec in additional_specs.items():
  folder=spec["root"]
  source_names=[*([spec["image"]] if spec.get("image") else []),*spec.get("provenance",[]),spec["json"],spec["analysis"],*spec["stderr"],*spec["forced"].values()]
  if "manifest" in spec: source_names.append(spec["manifest"])
  if spec.get("additional_commands_file"): source_names.append(spec["additional_commands_file"])
  source_names=list(dict.fromkeys(source_names))
  for name in source_names:
    path=folder/name
    if not path.is_file(): raise SystemExit(f"missing additional oracle source: {path}")
    data=path.read_bytes()
    additional_sources[f"{image}/{name}"]={"sha256":sha(data),"bytes":len(data),"lines":len(data.decode(errors="replace").splitlines())}
  parsed=json.loads((folder/spec["json"]).read_text())
  for key,value in leaves(parsed):
    additional_records.append({"image":image,"kind":"field","mode":"json","path":key,"presence":state(value),"value":value})
  for name,mode in [(spec["analysis"],"analysis"),*[(n,"stderr") for n in spec["stderr"]]]:
    path=folder/name
    raw=path.read_bytes(); lines=raw.decode("utf-8").splitlines()
    for index,line in enumerate(lines,1):
      m=re.match(r"\s*([^ ](?:.*?))\s{2,}(.*?)\s*$",line)
      additional_records.append({"image":image,"kind":"line","mode":mode,"source":name,"line":index,
        "line_sha256":sha(line.encode()),"raw":line,
        "meaning":{"label":m.group(1).strip(),"value":m.group(2).strip()} if m else None})
  for route,name in spec["forced"].items():
    parsed_conf=parse_conf((folder/name).read_text())
    universe=set(parsed_conf)|ROUTES
    for key in sorted(universe):
      value=parsed_conf.get(key,"__OMITTED__")
      additional_records.append({"image":image,"kind":"field","mode":"conf","invocation":"forced-route",
        "forced_route":route,"path":key,"presence":"OMITTED" if value=="__OMITTED__" else state(value),
        "value":None if value=="__OMITTED__" else value})
  if "manifest.json" in spec.get("provenance",[]):
    manifest=json.loads((folder/"manifest.json").read_text())
    for command in manifest["oracle_commands"]:
      additional_records.append({"image":image,"kind":"command","command":command["command"],
        "exit_code":command["exit_code"],"stdout":command["stdout"],"stderr":command["stderr"]})
  elif spec.get("commands_file"):
    command_text=(folder/spec["commands_file"]).read_text()
    if image.startswith("dada-"):
      commands=[]
      in_commands=False
      for line in command_text.splitlines():
        if line.startswith("Commands ("):
          in_commands=True
          continue
        if in_commands:
          match=spec["command_pattern"].match(line)
          if match and "lsprivilege-extract " in match.group(1): commands.append(match.group(1))
      for index, command in enumerate(commands):
        additional_records.append({"image":image,"kind":"command","command":command,
          "exit_code":0,"stdout":["rust-json.stdout","rust-analysis.stdout","rust-select_stack.conf"][index],
          "stderr":["rust-json.stderr",None,None][index]})
    else:
      for line in command_text.splitlines():
        match=re.match(r"^run=(\S+) exit=(\d+) args=(.*?) image=(.*)$",line)
        if match:
          run,code,args,input_image=match.groups()
          additional_records.append({"image":image,"kind":"command","command":f"lsprivilege-extract {input_image} {args}",
            "exit_code":int(code),"run":run})
  if spec.get("additional_commands_file"):
    for line in (folder/spec["additional_commands_file"]).read_text().splitlines():
      match=re.match(r"^run=(\S+) exit=(\d+) args=(.*?) image=(\S+) stdout=(\S+) stderr=(\S+)$",line)
      if match:
        run,code,args,input_image,stdout_name,stderr_name=match.groups()
        additional_records.append({"image":image,"kind":"command",
          "command":f"lsprivilege-extract {input_image} {args}","exit_code":int(code),"run":run,
          "stdout":stdout_name,"stderr":stderr_name})
additional_header={"kind":"header","format":"caller-parity-additional-oracle-inventory-v1",
  "sources":additional_sources,"source_file_count":len(additional_sources),
  "note":"This ledger is separate from the frozen A301SO/#798 849-row denominator."}
additional_out=OUT.with_name("caller-parity-additional-oracle-inventory.jsonl")
additional_out.write_text(json.dumps(additional_header,sort_keys=True)+"\n"+"".join(
  json.dumps(r,sort_keys=True,ensure_ascii=False)+"\n" for r in additional_records))
print(json.dumps({"additional_inventory":str(additional_out),"source_files":len(additional_sources),
  "field_rows":sum(r.get("kind")=="field" for r in additional_records),
  "diagnostic_lines":sum(r.get("kind")=="line" for r in additional_records),
  "rows":len(additional_records)},indent=2))
