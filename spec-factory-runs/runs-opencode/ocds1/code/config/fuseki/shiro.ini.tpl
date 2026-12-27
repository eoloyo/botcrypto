[main]
ssl.enabled = false
plainMatcher=org.apache.shiro.authc.credential.SimpleCredentialsMatcher
iniRealm.credentialsMatcher = $plainMatcher

[users]
reader=__FUSEKI_READ_PASSWORD__,read
updater=__FUSEKI_UPDATE_PASSWORD__,read,update
__FUSEKI_ADMIN_USER__=__FUSEKI_ADMIN_PASSWORD__,read,update,admin

[roles]
read = *
update = *
admin = *

[urls]
/$/ping = anon
/$/status = anon
/$/metrics = anon
/$/compact = authcBasic,roles[read]
/$/compact/** = authcBasic,roles[read]
/$/** = authcBasic,roles[admin]
/vocabulary/query = authcBasic,roles[read]
/vocabulary/update = authcBasic,roles[update]
/** = authcBasic,roles[read]
