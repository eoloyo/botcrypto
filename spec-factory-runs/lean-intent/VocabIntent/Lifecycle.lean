import VocabIntent.Model
namespace VocabIntent

/-- D8: any refused request (4xx) leaves the store exactly as it was. -/
theorem refused_changes_nothing (st : Store) (u : User) (op : Op) (h : (step st u op).2 ≥ 400) :
    (step st u op).1 = st := by
  revert h
  unfold step
  cases op <;> simp <;> (repeat' split) <;> simp_all

/-- D4: every version that `deprecateActive` returns is DEPRECATED. -/
theorem deprecateActive_all_deprecated (vs : List Version) : ∀ x ∈ deprecateActive vs, x.status = .deprecated := by
  intro x hx
  simp [deprecateActive] at hx
  obtain ⟨a, _, rfl⟩ := hx
  by_cases hs : a.status = .active
  · simp [hs]
  · simp [hs]
    cases h : a.status <;> simp_all

/-- D4: after a new version, exactly one version is ACTIVE: the new one, even when a manual reactivation had
    left several ACTIVE. -/
theorem addVersion_single_active (v : Vocab) (c d : String) :
    (addVersion v c d).versions.filter (fun x => x.status = .active) = [⟨v.versions.length + 1, .active, c, d⟩] := by
  simp only [addVersion, List.filter_append]
  have : (deprecateActive v.versions).filter (fun x => x.status = .active) = [] := by
    rw [List.filter_eq_nil_iff]
    intro x hx
    simp [deprecateActive_all_deprecated v.versions x hx]
  rw [this]
  simp

/-- D3: creating a version never changes the vocabulary status. -/
theorem addVersion_keeps_vocab_status (v : Vocab) (c d : String) : (addVersion v c d).status = v.status := rfl

/-- D3: changing the vocabulary status never changes a version. -/
theorem patchVocab_keeps_versions (v : Vocab) (s : Status) : ({ v with status := s } : Vocab).versions = v.versions := rfl

/-- D4: a version PATCH changes no other version. -/
theorem setVersion_others_unchanged (vs : List Version) (k : Nat) (s : Status) (i : Nat) (hi : i < vs.length)
    (hk : (vs.get ⟨i, hi⟩).num ≠ k) :
    (setVersion vs k s).get ⟨i, by simp [setVersion, hi]⟩ = vs.get ⟨i, hi⟩ := by
  simp [setVersion]
  intro heq
  exact absurd heq (by simpa using hk)

/-- D7: version numbers are 1, 2, ..., n. -/
def Numbered (v : Vocab) : Prop := v.versions.map (·.num) = List.range' 1 v.versions.length

theorem range'_snoc (s n : Nat) : List.range' s n ++ [s + n] = List.range' s (n + 1) := by
  induction n generalizing s with
  | zero => simp [List.range']
  | succ n ih =>
    simp only [List.range'] at *
    have := ih (s + 1)
    simp only [List.cons_append, List.cons.injEq, true_and]
    rw [show s + (n + 1) = s + 1 + n by omega]
    exact this

theorem addVersion_numbered (v : Vocab) (c d : String) (h : Numbered v) : Numbered (addVersion v c d) := by
  unfold Numbered at *
  simp only [addVersion, List.map_append, List.length_append, List.length_map, List.map_cons, List.map_nil]
  have hm : (deprecateActive v.versions).map (·.num) = v.versions.map (·.num) := by
    simp [deprecateActive, List.map_map, Function.comp_def]
    intro x _
    split <;> rfl
  have hl : (deprecateActive v.versions).length = v.versions.length := by simp [deprecateActive]
  rw [hm, h, hl]
  simpa [Nat.add_comm] using range'_snoc 1 v.versions.length

theorem setVersion_numbered (v : Vocab) (k : Nat) (s : Status) (h : Numbered v) :
    Numbered { v with versions := setVersion v.versions k s } := by
  unfold Numbered at *
  have hm : (setVersion v.versions k s).map (·.num) = v.versions.map (·.num) := by
    simp [setVersion, List.map_map, Function.comp_def]
    intro x _
    split <;> rfl
  have hl : (setVersion v.versions k s).length = v.versions.length := by simp [setVersion]
  simp only
  rw [hm, h, hl]

/-- Every vocabulary of the store is numbered 1..n. -/
def StoreNumbered (st : Store) : Prop := ∀ v ∈ st, Numbered v

theorem update_preserves (st : Store) (n : String) (f : Vocab → Vocab) (P : Vocab → Prop)
    (hst : ∀ v ∈ st, P v) (hf : ∀ v, P v → P (f v)) : ∀ v ∈ update st n f, P v := by
  intro v hv
  simp [update] at hv
  obtain ⟨w, hw, rfl⟩ := hv
  split
  · exact hf w (hst w hw)
  · exact hst w hw

/-- D7: every request keeps version numbers 1..n in every vocabulary. -/
theorem step_numbered (st : Store) (u : User) (op : Op) (h : StoreNumbered st) :
    StoreNumbered (step st u op).1 := by
  unfold step
  cases op with
  | read n => simp; (repeat' split) <;> simp_all
  | create n c d valid =>
    simp; (repeat' split) <;> try simp_all
    intro v hv
    simp at hv
    rcases hv with hv | rfl
    · exact h v hv
    · simp [Numbered, List.range']
  | newVersion n c d valid =>
    simp; (repeat' split) <;> try simp_all
    exact update_preserves st n _ Numbered h (fun v hv => addVersion_numbered v c d.trim hv)
  | patchVocab n s =>
    simp; (repeat' split) <;> try simp_all
    exact update_preserves st n _ Numbered h (fun v hv => by unfold Numbered at *; simpa using hv)
  | patchVersion n k s =>
    simp; (repeat' split) <;> try simp_all
    exact update_preserves st n _ Numbered h (fun v hv => setVersion_numbered v k s hv)

/-- D7, D4: in a numbered vocabulary the new version's number is the highest existing number plus 1. -/
theorem new_number_is_max_plus_one (v : Vocab) (h : Numbered v) (x : Version) (hx : x ∈ v.versions) :
    x.num < v.versions.length + 1 := by
  have : x.num ∈ v.versions.map (·.num) := List.mem_map_of_mem _ hx
  rw [h] at this
  simp [List.mem_range'] at this
  omega

end VocabIntent
