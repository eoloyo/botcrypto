import json, torch
from circuit_tracer.utils.caching import load_transcoders_from_cache
from circuit_tracer.replacement_model.replacement_model_nnsight import NNSightReplacementModel
from circuit_tracer.graph import Graph
torch.set_grad_enabled(False)
R = json.load(open("gemma_results.json")); P = R["prompt"]; toks = R["tokens"]
tc, _ = load_transcoders_from_cache("mntss/gemma-scope-transcoders", device=torch.device("cpu"), dtype=torch.bfloat16, lazy_decoder=True)
m = NNSightReplacementModel.from_pretrained_and_transcoders("google/gemma-2-2b", tc, device=torch.device("cpu"), dtype=torch.bfloat16)
g = Graph.from_pt("gemma_graph.pt")
act = {tuple(f): v.item() for f, v in zip(g.active_features.tolist(), g.activation_values)}
tok = m.tokenizer; ids = {w: tok(w, add_special_tokens=False).input_ids[0] for w in [" Brussels", " Belgium", " Amsterdam", " The", " Antwerp", " Paris"]}
A = toks.index(" Antwerp"); IS = len(toks) - 1
def run(iv, name, freeze=False):
    lg, _ = m.feature_intervention(P, iv, freeze_attention=freeze, return_activations=False)
    p = lg[0, -1].float().softmax(-1); v, i = p.topk(5)
    r = {"name": name, "top": [[tok.decode([int(t)]), x.item()] for x, t in zip(v, i)], "watch": {w: p[t].item() for w, t in ids.items()}}
    print(name, [(a, round(b, 3)) for a, b in r["top"]], flush=True); return r
def feats(layer, idx): return [(l, p, f) for (l, p, f) in act if l == layer and f == idx]
bel = feats(18, 8765); cap = feats(21, 5943); nl = feats(14, 3328)
print("Belgium feature at", [(p, toks[p], round(act[(l, p, f)], 1)) for l, p, f in bel])
print("capital feature at", [(p, toks[p], round(act[(l, p, f)], 1)) for l, p, f in cap])
print("Dutch feature at", [(p, toks[p], round(act[(l, p, f)], 1)) for l, p, f in nl])
res = [run([], "unchanged")]
res.append(run([(l, p, f, 0) for l, p, f in bel], "Belgium feature (18/8765) switched off"))
res.append(run([(l, p, f, 0) for l, p, f in cap], "capital-city feature (21/5943) switched off"))
for k in (4, 8):
    iv = [(l, p, f, 0) for l, p, f in bel] + [(14, A, 3328, k * max(act.get((14, A, 3328), 1.0), 1.0))]
    res.append(run(iv, f"Belgium off, Dutch feature (14/3328) on Antwerp x{k}"))
json.dump(res, open("gemma_interventions.json", "w"))
