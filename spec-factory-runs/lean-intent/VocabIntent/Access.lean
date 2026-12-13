import VocabIntent.Model
namespace VocabIntent

/-- D17, D51: without a valid token every request gets 401 and changes nothing, whatever it asks. -/
theorem unauthenticated_401 (st : Store) (u : User) (op : Op) (h : u.authenticated = false) :
    step st u op = (st, 401) := by
  simp [step, h]

/-- D16, D17: an authenticated user with neither role gets 403 on everything and changes nothing. -/
theorem noRole_403 (st : Store) (u : User) (op : Op) (ha : u.authenticated = true) (hr : u.role = .noRole) :
    step st u op = (st, 403) := by
  simp [step, ha, hr]

/-- D16, D46 abuse case 2: a viewer gets 403 on every write and changes nothing. -/
theorem viewer_write_403 (st : Store) (u : User) (op : Op) (ha : u.authenticated = true) (hr : u.role = .viewer)
    (hw : op.isWrite = true) : step st u op = (st, 403) := by
  simp [step, ha, hr, hw]

/-- D16: a viewer may read: a read is never refused for the role. -/
theorem viewer_read (st : Store) (n : String) :
    step st viewer (.read n) = step st admin (.read n) := by
  simp [step, viewer, admin, Op.isWrite]

/-- D16: an admin can do everything a viewer can (reads give the same answer), and is never refused for the role. -/
theorem admin_never_403 (st : Store) (op : Op) : (step st admin op).2 ≠ 403 := by
  unfold step
  simp only [admin]
  cases op <;> simp <;> (repeat' split) <;> simp

end VocabIntent
