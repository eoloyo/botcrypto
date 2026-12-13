import VocabIntent
open VocabIntent

/-!
Test oracle: the proved model as an executable. It reads one request per line on stdin (tab-separated) and prints,
per request, the status code the model expects and the model's state of the vocabulary the request names.

Input:  <user>\t<op>\t<args...>
  user: admin | viewer | norole | anonymous
  op:   create <name> <contentId> <desc> <valid 0|1>
        newVersion <name> <contentId> <desc> <valid 0|1>
        patchVocab <name> <ACTIVE|DEPRECATED>
        patchVersion <name> <n> <ACTIVE|DEPRECATED>
        read <name>
Output: <code>\t<state>   where state is "-" (no such vocabulary) or "<STATUS>|<n>:<A|D>,<n>:<A|D>,..."
-/

def parseUser : String → Option User
  | "admin" => some admin
  | "viewer" => some viewer
  | "norole" => some noRole
  | "anonymous" => some anonymous
  | _ => none

def parseStatus : String → Option Status
  | "ACTIVE" => some .active
  | "DEPRECATED" => some .deprecated
  | _ => none

def parseOp : List String → Option Op
  | ["create", n, c, d, v] => some (.create n c d (v == "1"))
  | ["newVersion", n, c, d, v] => some (.newVersion n c d (v == "1"))
  | ["patchVocab", n, s] => (parseStatus s).map (.patchVocab n)
  | ["patchVersion", n, k, s] => do let k ← k.toNat?; let s ← parseStatus s; pure (.patchVersion n k s)
  | ["read", n] => some (.read n)
  | _ => none

def VocabIntent.Op.target : Op → String
  | .create n .. | .newVersion n .. | .patchVocab n _ | .patchVersion n .. | .read n => n

def showStatus : Status → String
  | .active => "ACTIVE"
  | .deprecated => "DEPRECATED"

def showVocab (st : Store) (n : String) : String :=
  match findVocab st n with
  | none => "-"
  | some v =>
    showStatus v.status ++ "|" ++
      ",".intercalate (v.versions.map (fun x => toString x.num ++ ":" ++ (if x.status = .active then "A" else "D")))

partial def loop (st : Store) (stdin : IO.FS.Stream) (stdout : IO.FS.Stream) : IO Unit := do
  let line ← stdin.getLine
  if line.isEmpty then return
  let line := line.trimRight
  if line.isEmpty then loop st stdin stdout else
  match line.splitOn "\t" with
  | u :: rest =>
    match parseUser u, parseOp rest with
    | some user, some op =>
      let (st', code) := step st user op
      stdout.putStrLn s!"{code}\t{showVocab st' op.target}"
      stdout.flush
      loop st' stdin stdout
    | _, _ =>
      stdout.putStrLn s!"ERR\tcannot parse: {line}"
      stdout.flush
      loop st stdin stdout
  | [] => loop st stdin stdout

def main : IO Unit := do
  loop [] (← IO.getStdin) (← IO.getStdout)
