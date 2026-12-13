import VocabIntent.Model
namespace VocabIntent

/-! Concrete request sequences, checked by compiled evaluation (native_decide: it trusts the Lean compiler, unlike the
    kernel-checked theorems in Access and Lifecycle). They show states the decisions allow that a spec owner
    may not expect: questions, not errors. -/

def activeNums (st : Store) (n : String) : List Nat :=
  match findVocab st n with
  | some v => (v.versions.filter (fun x => x.status = .active)).map (·.num)
  | none => []

def vocabStatus (st : Store) (n : String) : Option Status := (findVocab st n).map (·.status)

/-- Q1 (D4): after a manual reactivation two versions are ACTIVE at the same time. -/
def q1 := run [(admin, .create "Colors" "c1" "d" true), (admin, .newVersion "Colors" "c2" "d" true),
               (admin, .patchVersion "Colors" 1 .active)]
example : q1.2 = [201, 201, 200] ∧ activeNums q1.1 "Colors" = [1, 2] := by native_decide

/-- Q2 (D3, D4): an ACTIVE vocabulary with no ACTIVE version: its only version was deprecated by hand.
    There is then no 'latest ACTIVE version' (D5), while the list shows the vocabulary as ACTIVE. -/
def q2 := run [(admin, .create "Colors" "c1" "d" true), (admin, .patchVersion "Colors" 1 .deprecated)]
example : q2.2 = [201, 200] ∧ vocabStatus q2.1 "Colors" = some .active ∧ activeNums q2.1 "Colors" = [] := by native_decide

/-- Q3 (D3): a new version of a DEPRECATED vocabulary is created ACTIVE, the vocabulary stays DEPRECATED, so the
    new version is effectively deprecated from the moment it exists. -/
def q3 := run [(admin, .create "Colors" "c1" "d" true), (admin, .patchVocab "Colors" .deprecated),
               (admin, .newVersion "Colors" "c2" "d" true)]
example : q3.2 = [201, 200, 201] ∧ vocabStatus q3.1 "Colors" = some .deprecated ∧ activeNums q3.1 "Colors" = [2] := by
  native_decide

/-- Q4 (D46, D4): after the latest version was deprecated by hand, resubmitting the same content and description
    is refused (409); the only way back is a PATCH to ACTIVE. -/
def q4 := run [(admin, .create "Colors" "c1" "d" true), (admin, .patchVersion "Colors" 1 .deprecated),
               (admin, .newVersion "Colors" "c1" "d" true)]
example : q4.2 = [201, 200, 409] ∧ activeNums q4.1 "Colors" = [] := by native_decide

/-- Q5 (D37, D51): names are unique case-insensitively, and the 409 comes before content validation:
    a duplicate name with invalid content is 409, not 400. -/
def q5 := run [(admin, .create "Colors" "c1" "d" true), (admin, .create "COLORS" "bad" "d" false)]
example : q5.2 = [201, 409] := by native_decide

/-- Q6 (D46): a description that differs only by surrounding spaces counts as identical. -/
def q6 := run [(admin, .create "Colors" "c1" "d" true), (admin, .newVersion "Colors" "c1" "  d " true)]
example : q6.2 = [201, 409] := by native_decide

end VocabIntent
