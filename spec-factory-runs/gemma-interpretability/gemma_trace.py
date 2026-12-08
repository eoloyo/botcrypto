import json, time, sys, urllib.request, torch
from circuit_tracer.utils.caching import load_transcoders_from_cache
from circuit_tracer import attribute
from circuit_tracer.graph import prune_graph, compute_node_influence, compute_graph_scores
torch.set_grad_enabled(False)
PROMPT = "Fact: the capital of the country containing Antwerp is"
T0 = time.time(); log = lambda *a: print(f"[{time.time()-T0:6.0f}s]", *a, flush=True)
from transformers import AutoModelForCausalLM, AutoTokenizer
out = {"prompt": PROMPT}
# 1. logit lens over 26 layers, with plain transformers (one copy of the weights)
tok = AutoTokenizer.from_pretrained("google/gemma-2-2b")
hf = AutoModelForCausalLM.from_pretrained("google/gemma-2-2b", torch_dtype=torch.bfloat16)
ids = tok(PROMPT, return_tensors="pt"); out["tokens"] = [tok.decode([int(t)]) for t in ids.input_ids[0]]
o = hf(**ids, output_hidden_states=True); cap = hf.config.final_logit_softcapping
def probs(x):
    l = hf.lm_head(hf.model.norm(x)).float()
    if cap: l = torch.tanh(l / cap) * cap
    return l.softmax(-1)
single = lambda w: tok(w, add_special_tokens=False).input_ids[0]
watch = {w: single(w) for w in [" Brussels", " Belgium", " Antwerp"]}
rows = []
hs = o.hidden_states  # embeddings + one per layer; the last one already has the final norm applied in HF Gemma2
for L in range(1, len(hs) - 1):
    p = probs(hs[L][0, -1]); v, i = p.topk(5)
    rows.append({"layer": L - 1, "top": [[tok.decode([int(t)]), x.item()] for x, t in zip(v, i)],
                 "watch": {w: [p[t].item(), int((p > p[t]).sum()) + 1] for w, t in watch.items()}})
fp = o.logits[0, -1].float().softmax(-1); v, i = fp.topk(5)
out["final"] = [[tok.decode([int(t)]), x.item()] for x, t in zip(v, i)]
rows.append({"layer": len(hs) - 2, "top": out["final"], "watch": {w: [fp[t].item(), int((fp > fp[t]).sum()) + 1] for w, t in watch.items()}})
out["lens"] = rows
log("lens done", out["final"][:2])
for r in rows: print(r["layer"], r["top"][0][0], {k: (round(a, 3), b) for k, (a, b) in r["watch"].items()})
json.dump(out, open("gemma_results.json", "w"))
del hf, o, hs; import gc; gc.collect()
from circuit_tracer.replacement_model.replacement_model_nnsight import NNSightReplacementModel
tc, _ = load_transcoders_from_cache("mntss/gemma-scope-transcoders", device=torch.device("cpu"), dtype=torch.bfloat16, lazy_decoder=True)
model = NNSightReplacementModel.from_pretrained_and_transcoders("google/gemma-2-2b", tc, device=torch.device("cpu"), dtype=torch.bfloat16)
log("replacement model loaded")
# 2. attribution graph
torch.set_grad_enabled(True)
g = attribute(PROMPT, model, max_n_logits=5, desired_logit_prob=0.9, batch_size=64, max_feature_nodes=4096, offload="cpu", verbose=True)
torch.set_grad_enabled(False)
g.to_pt("gemma_graph.pt"); log("attribution done", g.adjacency_matrix.shape)
rep, comp = compute_graph_scores(g); out["scores"] = {"replacement": rep, "completeness": comp}; log("scores", rep, comp)
# 3. prune and pick the most influential features
nl, nt, nf = len(g.logit_targets), len(g.input_tokens), len(g.selected_features)
w = torch.zeros(g.adjacency_matrix.shape[0]); w[-nl:] = g.logit_probabilities
infl = compute_node_influence(g.adjacency_matrix, w)
pr = prune_graph(g, node_threshold=0.8, edge_threshold=0.98)
keep = [k for k in torch.argsort(infl[:nf], descending=True).tolist() if pr.node_mask[k]][:40]
feats = []
for k in keep:
    L, pos, idx = g.active_features[g.selected_features[k]].tolist()
    feats.append({"node": k, "layer": L, "pos": pos, "idx": idx, "act": g.activation_values[g.selected_features[k]].item() if g.activation_values.numel() > nf else None, "infl": infl[k].item()})
# 4. labels from Neuronpedia (public feature ids only)
for f in feats:
    try:
        d = json.load(urllib.request.urlopen(f"https://www.neuronpedia.org/api/feature/gemma-2-2b/{f['layer']}-gemmascope-transcoder-16k/{f['idx']}", timeout=20))
        ex = d.get("explanations") or []; f["label"] = ex[0]["description"] if ex else ""
        f["pos_str"] = [t for t in d.get("pos_str", [])][:6]
    except Exception as e: f["label"] = ""; f["err"] = str(e)[:80]
    print(f["layer"], out["tokens"][f["pos"]], f["idx"], round(f["infl"], 4), f.get("label"), flush=True)
# edges among kept nodes: features, tokens (embeddings) and logits
A = g.adjacency_matrix
tok_nodes = list(range(A.shape[0] - nl - nt, A.shape[0] - nl)); logit_nodes = list(range(A.shape[0] - nl, A.shape[0]))
nodes = keep + tok_nodes + logit_nodes
sub = A[nodes][:, nodes].float()   # rows = target, cols = source
edges = [[nodes[c], nodes[r], sub[r, c].item()] for r in range(len(nodes)) for c in range(len(nodes)) if abs(sub[r, c]) > 0]
edges.sort(key=lambda e: -abs(e[2]))
out["graph"] = {"features": feats, "tok_nodes": tok_nodes, "logit_nodes": logit_nodes,
                "logits": [[tok.decode([int(t.token_id if hasattr(t, 'token_id') else t)]) if not hasattr(t, 'token_str') else t.token_str, p.item()] for t, p in zip(g.logit_targets, g.logit_probabilities)],
                "edges": edges[:400], "n_features_total": nf}
json.dump(out, open("gemma_results.json", "w")); log("done")
