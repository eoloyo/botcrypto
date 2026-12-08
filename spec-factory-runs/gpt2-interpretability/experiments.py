import json, torch
from transformer_lens import HookedTransformer, utils
torch.set_grad_enabled(False); torch.manual_seed(0)
m = HookedTransformer.from_pretrained("gpt2"); L, H = m.cfg.n_layers, m.cfg.n_heads
dec = lambda t: m.tokenizer.decode([int(t)])
out = {}

def lens(prompt, target):
    _, cache = m.run_with_cache(prompt)
    acc, labels = cache.accumulated_resid(layer=-1, incl_mid=False, pos_slice=-1, return_labels=True)
    probs = m.unembed(cache.apply_ln_to_stack(acc, layer=-1, pos_slice=-1)).softmax(-1)[:, 0]
    tid = m.to_single_token(target); rows = []
    for lab, p in zip(labels, probs):
        v, i = p.topk(5)
        rows.append({"layer": lab, "target_p": p[tid].item(), "target_rank": int((p > p[tid]).sum()) + 1,
                     "top": [[dec(t), x.item()] for x, t in zip(v, i)]})
    return {"prompt": prompt, "tokens": m.to_str_tokens(prompt), "target": target, "rows": rows}
out["lens"] = [lens("Brussels is the capital of", " Belgium"),
               lens("When Mary and John went to the store, John gave a drink to", " Mary")]

s = "The Atomium in Brussels was built for the 1958 World's Fair, and it still stands today."
toks = m.to_tokens(s); lp = m(toks).log_softmax(-1)[0]
conf = []
for k in range(1, toks.shape[1]):
    p = lp[k - 1].exp(); t = toks[0, k]; v, i = p.topk(3)
    conf.append({"token": dec(t), "p": p[t].item(), "rank": int((p > p[t]).sum()) + 1, "alts": [[dec(a), x.item()] for x, a in zip(v, i)]})
out["confidence"] = {"sentence": s, "tokens": conf}

rnd = torch.randint(1000, 20000, (1, 40)); seq = torch.cat([torch.tensor([[m.tokenizer.bos_token_id]]), rnd, rnd], 1)
_, cache = m.run_with_cache(seq); n = 40; score = torch.zeros(L, H)
for l in range(L):
    pat = cache["pattern", l][0]
    score[l] = pat.diagonal(offset=-(n - 1), dim1=-2, dim2=-1)[:, 1:].mean(-1)  # attend from 2nd copy to token after 1st occurrence
out["induction"] = {"score": score.tolist()}
best = divmod(int(score.argmax()), H)
text = "The verifier checks the stack, then the judge scores the build. The verifier checks the stack, then the judge scores the build."
_, c2 = m.run_with_cache(text); prev = [0]
out["induction"]["best"] = list(best); out["induction"]["text_tokens"] = m.to_str_tokens(text)
out["induction"]["pattern"] = c2["pattern", best[0]][0, best[1]].tolist()
p0 = c2["pattern", 0][0]  # contrast: a previous-token head (4.11 is known)
out["induction"]["prev_head"] = [4, 11]; out["induction"]["prev_pattern"] = c2["pattern", 4][0, 11].tolist()

clean = "When Mary and John went to the store, John gave a drink to"
corr = "When Mary and John went to the store, Mary gave a drink to"
ct, kt = m.to_tokens(clean), m.to_tokens(corr); A, B = m.to_single_token(" Mary"), m.to_single_token(" John")
diff = lambda lg: (lg[0, -1, A] - lg[0, -1, B]).item()
clg, ccache = m.run_with_cache(ct); klg = m(kt); cd, kd = diff(clg), diff(klg)
norm = lambda d: (d - kd) / (cd - kd)
T = ct.shape[1]; resid = torch.zeros(L, T)
for l in range(L):
    for pos in range(T):
        def hook(act, hook, pos=pos): act[:, pos] = ccache[hook.name][:, pos]; return act
        resid[l, pos] = norm(diff(m.run_with_hooks(kt, fwd_hooks=[(utils.get_act_name("resid_pre", l), hook)])))
heads = torch.zeros(L, H)
for l in range(L):
    for h in range(H):
        def hk(act, hook, h=h): act[:, :, h] = ccache[hook.name][:, :, h]; return act
        heads[l, h] = norm(diff(m.run_with_hooks(kt, fwd_hooks=[(utils.get_act_name("z", l), hk)])))
out["patching"] = {"clean": clean, "corrupt": corr, "tokens": m.to_str_tokens(clean), "clean_diff": cd, "corrupt_diff": kd,
                   "clean_p_mary": clg[0, -1].softmax(-1)[A].item(), "resid": resid.tolist(), "heads": heads.tolist()}
json.dump(out, open("results.json", "w"))
print("best induction head", best, round(score.max().item(), 3)); print("logit diff clean/corrupt", round(cd, 2), round(kd, 2), "p(Mary)", round(out["patching"]["clean_p_mary"], 3))
top = sorted([(heads[l, h].item(), l, h) for l in range(L) for h in range(H)], key=lambda x: -abs(x[0]))[:8]
print("top heads", [(f"{l}.{h}", round(v, 2)) for v, l, h in top])
for r in out["lens"][0]["rows"]: print(r["layer"], round(r["target_p"], 3), r["target_rank"], r["top"][0])
