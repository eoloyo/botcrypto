import Lake
open Lake DSL

package «lean-intent»

@[default_target]
lean_lib VocabIntent

lean_exe oracle where
  root := `Oracle
