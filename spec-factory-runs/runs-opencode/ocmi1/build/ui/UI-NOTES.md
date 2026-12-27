# UI notes

## Free text under D55 and D177

Tests do not depend on the wording of these undecided texts.

| Area | Free text |
|---|---|
| Shell | Skip to main content; Main navigation; Log out; Dismiss notification. |
| List | All statuses; Vocabulary filters; Apply filters; Loading vocabularies. |
| Details | Status:; Version history; Loading version history. |
| Create | New vocabulary. |
| Update | Update vocabulary. |
| External list | Loading external vocabularies; No external vocabularies found.; Remove external vocabulary. |
| External form | Register external vocabulary; One URI per line. |
| Loading failures | The external vocabulary list could not be loaded. Other load failures use the decided D34 and D35 texts. |
| Field validation | Name must be 3 to 64 characters, start with an uppercase letter, and contain only letters and digits.; Description is required and must contain at most 1000 characters.; Change log is required and must contain at most 1000 characters.; Namespace URI must be an absolute URI with a scheme.; At most 20 alias URIs are allowed.; Each alias URI must be an absolute URI with a scheme.; Alias URIs must be unique and different from the namespace URI.; Description must contain at most 1000 characters.; Vocabulary file is required. |
| Download and action failures | The API problem detail is shown without an additional decided prefix except where D72 fixes one. |

The empty internal list shows `No vocabularies found.` and no page counter. The empty external list follows the same pattern.

## Turtle parser differences

N3 1.26.0 supplies the browser syntax check and Jena supplies the authoritative server check under D200. No known case where N3 rejects Turtle accepted by Jena remains. Parser-generated syntax messages can differ. The UI extracts line and column when present and otherwise shows the N3 message. Tests check behavior and line information, not parser wording.

## Visual design

The Figma source and image are not present in the input. Layout and visual styling are therefore build choices. Decided labels, roles, tables, regions, keyboard behavior, and status mappings are implemented and tested.
