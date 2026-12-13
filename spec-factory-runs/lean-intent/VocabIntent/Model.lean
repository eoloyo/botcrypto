/-
  Business intent of the simpl-open Vocabulary Manager, as a Lean 4 model.

  Source: the factory's recorded decisions (decisions/decisions.md, run 14) and the state tables of glossary.md.
  Each definition names the decisions it encodes. Abstracted on purpose:
  - content validation (D9, D10) is a Boolean the caller supplies (`valid`): the model fixes WHEN validation runs
    and what a failure does, not how Turtle is parsed;
  - field rules and request shape (D37, D49, D52, 413, 415) are not modelled: the model only receives well-formed
    requests;
  - texts, dates, creators, warnings and external vocabularies are left out.
-/
namespace VocabIntent

inductive Status where
  | active
  | deprecated
  deriving DecidableEq, Repr, Inhabited

/-- D16: two realm roles; `noRole` is an authenticated user with neither. -/
inductive Role where
  | admin
  | viewer
  | noRole
  deriving DecidableEq, Repr

/-- D17: `authenticated = false` stands for no token or an invalid token. -/
structure User where
  authenticated : Bool
  role : Role
  deriving Repr

structure Version where
  num : Nat
  status : Status
  content : String
  desc : String
  deriving DecidableEq, Repr

/-- D3: the vocabulary status is a flag of its own, separate from the version statuses. Versions oldest first. -/
structure Vocab where
  name : String
  status : Status
  versions : List Version
  deriving DecidableEq, Repr

abbrev Store := List Vocab

inductive Op where
  /-- POST /vocabularies -/
  | create (name content desc : String) (valid : Bool)
  /-- POST /vocabularies/{name}/versions -/
  | newVersion (name content desc : String) (valid : Bool)
  /-- PATCH /vocabularies/{name} -/
  | patchVocab (name : String) (s : Status)
  /-- PATCH /vocabularies/{name}/versions/{n} -/
  | patchVersion (name : String) (n : Nat) (s : Status)
  /-- any GET on a vocabulary -/
  | read (name : String)
  deriving Repr

/-- D16: the write operations. -/
def Op.isWrite : Op → Bool
  | .read _ => false
  | _ => true

/-- D37: names are unique case-insensitively. -/
def sameName (a b : String) : Bool := a.toLower == b.toLower

def findVocab (st : Store) (n : String) : Option Vocab := st.find? (fun v => sameName v.name n)

def update (st : Store) (n : String) (f : Vocab → Vocab) : Store :=
  st.map (fun v => if sameName v.name n then f v else v)

/-- D4: creating a version sets every older ACTIVE version to DEPRECATED. -/
def deprecateActive (vs : List Version) : List Version :=
  vs.map (fun v => if v.status = .active then { v with status := .deprecated } else v)

/-- D4, D7: the new version is ACTIVE and numbered one above the others (versions are 1..n, see `numbered_step`).
    D3: the vocabulary status does not change. -/
def addVersion (v : Vocab) (content desc : String) : Vocab :=
  { v with versions := deprecateActive v.versions ++ [⟨v.versions.length + 1, .active, content, desc⟩] }

/-- D4: a version PATCH sets only that version's status. -/
def setVersion (vs : List Version) (k : Nat) (s : Status) : List Version :=
  vs.map (fun x => if x.num = k then { x with status := s } else x)

/-- D5: the latest version is the highest-numbered one, whatever its status (versions are kept oldest first). -/
def latest? (v : Vocab) : Option Version := v.versions.getLast?

/-- D46: identical to the latest version = same content bytes and same trimmed description. -/
def identicalToLatest (v : Vocab) (content desc : String) : Bool :=
  match latest? v with
  | some l => l.content == content && l.desc == desc.trim
  | none => false

/-- One request. Returns the new store and the HTTP status code.
    D51 order of checks: 401, 403, (415, 413, 400 shape: not modelled), 404, 409, then content validation (400).
    D8: every 4xx leaves the store unchanged. -/
def step (st : Store) (u : User) (op : Op) : Store × Nat :=
  if u.authenticated = false then (st, 401)
  else if u.role = .noRole ∨ (u.role = .viewer ∧ op.isWrite = true) then (st, 403)
  else
    match op with
    | .read n =>
      match findVocab st n with
      | none => (st, 404)
      | some _ => (st, 200)
    | .create n c d valid =>
      match findVocab st n with
      | some _ => (st, 409)
      | none => if valid then (st ++ [⟨n, .active, [⟨1, .active, c, d.trim⟩]⟩], 201) else (st, 400)
    | .newVersion n c d valid =>
      match findVocab st n with
      | none => (st, 404)
      | some v =>
        if identicalToLatest v c d then (st, 409)
        else if valid then (update st n (fun w => addVersion w c d.trim), 201) else (st, 400)
    | .patchVocab n s =>
      match findVocab st n with
      | none => (st, 404)
      | some v => if v.status = s then (st, 409) else (update st n (fun w => { w with status := s }), 200)
    | .patchVersion n k s =>
      match findVocab st n with
      | none => (st, 404)
      | some v =>
        match v.versions.find? (fun x => x.num = k) with
        | none => (st, 404)
        | some x =>
          if x.status = s then (st, 409)
          else (update st n (fun w => { w with versions := setVersion w.versions k s }), 200)

/-- Run a sequence of requests from an empty store. -/
def run (reqs : List (User × Op)) : Store × List Nat :=
  reqs.foldl (fun (acc : Store × List Nat) (r : User × Op) =>
    let (st', code) := step acc.1 r.1 r.2
    (st', acc.2 ++ [code])) ([], [])

/-- D3: effectively deprecated = its own status or its vocabulary's status is DEPRECATED. -/
def effectivelyDeprecated (v : Vocab) (x : Version) : Bool :=
  x.status = .deprecated || v.status = .deprecated

def admin : User := ⟨true, .admin⟩
def viewer : User := ⟨true, .viewer⟩
def noRole : User := ⟨true, .noRole⟩
def anonymous : User := ⟨false, .noRole⟩

end VocabIntent
