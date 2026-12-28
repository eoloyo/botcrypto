"""Mistral's own API was used up while Mistral 5 Flash finished the UI suite. GLM 5.3 Flash (Ollama) goes on in the same session;
the rest of step ui is the engine's own. Then --from fix."""
import sys
sys.path.insert(0,"/root/vm/sail2/pipeline"); import run as R
r=R.Run("vocabulary-manager","msds1",False,"/root/vm/agents-msds1.yaml"); R.hold_run_lock(r.dir); r.seal_engine()
sid="ses_d45acdd53ffeVtzy9AaZlFXsFn"; r.rl.step="ui"
r.rl.event("note",step="ui",what="Mistral's own API was used up at 02:04 UTC; GLM 5.3 Flash on Ollama takes over the test side (the owner's choice) and goes on in the session of Mistral 5 Flash. The machine restarted in between; the stack starts with an empty store")
r.mark("ui",status="running",start=R.now(),error=None)
msg=("Your work was stopped by a usage limit; nothing of it was lost. The stack was started again and its store is empty now. Go on where you were: "
     "make the row lookup of the external viewer scenario safe for more than one page, look for the same weakness in your other UI scenarios, run the UI suite once more, "
     "and finish the task of the brief with the final answer it asks for. Do not weaken a scenario to make the application pass.")
agent,state,first=r.agent,r.harness_state,[1]
def go(step,label,prompt,own,**k):
    return agent(step,label,msg,own,resume=sid,**k) if label=="ui_60" else agent(step,label,prompt,own,**k)
def harness():   # the first call: the harness changed before the interruption too, so the API suite must run again
    return {"before the interruption":""} if first and first.pop() else state()
r.agent,r.harness_state=go,harness
r.s_stack(); r.s_ui()
r.mark("ui",status="done",end=R.now(),note="finished by resume-ui.py; the test writer changed from Mistral 5 Flash to GLM 5.3 Flash")
print("ui: done after the resume",flush=True)
