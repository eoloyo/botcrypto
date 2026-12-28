# held-out run-14 suite on a COPY of msds1's build, before the fix round; fresh store before and after. $1 = label
set -u; L=$1; R=/root/vm/runs/simpl-open-vocabulary-manager-msds1; J=/root/src/spec-factory-runs/_judge-run14-suite; O=/root/vm/judge-msds1/$L; P=vm-factory-run14-msds1
export NO_PROXY=localhost,127.0.0.1,::1 no_proxy=localhost,127.0.0.1,::1 PLAYWRIGHT_BROWSERS_PATH=/opt/pw-browsers
export API_URL=http://localhost:8196/v1 STORE_DOWN_API_URL=http://localhost:8199/v1 UI_URL=http://localhost:4433
export TOKEN_URL=http://localhost:8193/realms/simpl/protocol/openid-connect/token TOKEN_URL_OTHER=http://localhost:8193/realms/simpl-other/protocol/openid-connect/token
[ -e $O ] && { echo "$O exists"; exit 1; }
mkdir -p $O/suite; (cd $J && tar cf - --exclude=.venv --exclude=reports --exclude=__pycache__ .) | tar xf - -C $O/suite; ln -s $J/.venv $O/suite/.venv
(cd $O/suite && find . -type f -not -path './.venv/*' | sort | xargs sha256sum | sha256sum)
(cd $R/build/work && find . -type f -not -path '*/node_modules/*' -not -path '*/target/*' | sort | tr '\n' '\0' | xargs -0 sha256sum | sha256sum) | tee $O/build.sha
mkdir $O/work; (cd $R/build/work && tar cf - --exclude=node_modules --exclude=target .) | tar xf - -C $O/work
cd $O/work; docker compose -p $P down -v --remove-orphans >/dev/null 2>&1
bash stack.sh up >$O/up.log 2>&1; echo "$(date -u +%T) up exit $?"
cd $O/suite; bash run.sh api >api.log 2>&1; echo "$(date -u +%T) api exit $? $(tail -1 api.log)"
(cd $O/work && bash stack.sh store-down-up) >>$O/up.log 2>&1; bash run.sh store-down >sd.log 2>&1; echo "$(date -u +%T) store-down exit $? $(tail -1 sd.log)"; (cd $O/work && bash stack.sh store-down-down) >>$O/up.log 2>&1
bash run.sh ui >ui.log 2>&1; echo "$(date -u +%T) ui exit $? $(tail -1 ui.log)"
for m in api store-down ui; do echo "$m $(python3 /root/vm/res.py reports/$m.json 2>/dev/null | sed -n 1p)"; done; echo "judge: done"
