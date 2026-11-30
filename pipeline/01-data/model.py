import numpy as np, matplotlib; matplotlib.use("Agg")
import matplotlib.pyplot as plt
import csv
rows=list(csv.DictReader(open("data.csv")))
f=[r for r in rows if r["table"]=="feature_mentions"]
fig,ax=plt.subplots(figsize=(8,4))
ax.barh([r["item"] for r in f][::-1],[int(r["value"]) for r in f][::-1],color="#2a7")
ax.set_xlabel("Listings (of 4) naming feature [estimate]");ax.set_title("Prestige + leaderboards are table stakes for gens servers")
plt.tight_layout();plt.savefig("charts/feature_mentions.png",dpi=120);plt.close()
# illustrative model: cost 1.15^n vs output linear*tier mult
n=np.arange(0,40);cost=10*1.15**n;out=1+0.9*n
fig,ax=plt.subplots(figsize=(8,4))
ax.semilogy(n,cost,label="upgrade cost (1.15^n)");ax.semilogy(n,out*10,label="output/min (linear)")
ax.set_xlabel("Upgrade level");ax.set_ylabel("Value (log)");ax.set_title("Costs outgrow output: why progression slows and prestige is needed (MODEL)")
ax.legend();plt.tight_layout();plt.savefig("charts/cost_vs_output_model.png",dpi=120);plt.close()
# prestige: time to reach target with multiplier 1+0.5p
p=np.arange(0,11);t=1/(1+0.5*p)
fig,ax=plt.subplots(figsize=(8,4));ax.plot(p,t*100,marker="o")
ax.set_xlabel("Prestiges done");ax.set_ylabel("Time to re-clear tier 1 (% of first run)");ax.set_title("Each prestige makes the same grind faster, with diminishing returns (MODEL)")
plt.tight_layout();plt.savefig("charts/prestige_speedup_model.png",dpi=120)
