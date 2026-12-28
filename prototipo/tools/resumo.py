"""Lê uma exportação local. Sem bibliotecas externas, sem rede e sem imprimir notas."""
import json
from collections import Counter, defaultdict
from datetime import datetime
import argparse

def summary(data):
    if data["schema"] != 1:
        raise ValueError("Formato desconhecido")
    rows = {item["ref"]: item for item in data["versions"]}
    counts = Counter()
    seen = defaultdict(dict)
    for scan in data["attempts"]:
        counts[scan["mode"], scan["result"]] += 1
        for key in scan["versionRefs"]:
            row = rows[key]
            seen[row["source"]][row["id"]] = row
    return counts, seen

def instant(s):
    return datetime.fromisoformat(s.replace("Z", "+00:00"))

def report(data):
    counts, sources = summary(data)
    print("Tentativas de leitura")
    for (mode, result), n in sorted(counts.items()):
        print(f"  {mode} / {result} = {n}")
    if not sources:
        print("Nenhuma sessão importada.")
    for source, records in sorted(sources.items()):
        latest = sorted(records.values(), key=lambda r: instant(r["end"]))
        print(f"\n{source}  —  {len(latest)} sessões distintas observadas")
        print("Com fases =",sum(bool(r["stages"]) for r in latest))
        print("Com tempo de sono estimável =",sum(r["asleepMs"] is not None for r in latest))
        print("Com revisões =",sum(r["revision"] > 1 for r in latest))
        for row in latest:
            length = row["durationMs"] // 60000
            sleep = "indeterminado" if row["asleepMs"] is None else str(row["asleepMs"] // 60000) + " min"
            first = instant(row["recordFirstSeenAt"])
            lag = int((first-instant(row["end"])).total_seconds() // 60)
            print(f'  Fim {row["end"]} / sessão {length} min / sono {sleep} / até à primeira leitura {lag} min')
    print("\nHorários em UTC. Inclui sessões históricas e sestas. O intervalo até à leitura não mede por si só a latência do Mi Fitness.")

if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("ficheiro")
    args = ap.parse_args()
    with open(args.ficheiro,encoding="utf-8") as f:
        report(json.load(f))
