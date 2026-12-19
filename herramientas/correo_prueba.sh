#!/bin/bash
# Un buzón de mentira con TLS de verdad (IMAP en 993 y SMTP en 465) para la prueba en el emulador.
set -e
D=/tmp/correo; sudo rm -rf $D; mkdir -p $D/mail $D/enviado $D/run; R="$(dirname "$0")/prueba_android/res/raw"; mkdir -p "$R"
openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj "/CN=CA de prueba" -addext "basicConstraints=critical,CA:TRUE" -keyout $D/ca.key -out $D/ca.pem 2>/dev/null
openssl req -newkey rsa:2048 -nodes -subj "/CN=10.0.2.2" -keyout $D/s.key -out $D/s.csr 2>/dev/null
printf "subjectAltName=DNS:10.0.2.2,IP:10.0.2.2\nextendedKeyUsage=serverAuth\n" > $D/ext
openssl x509 -req -in $D/s.csr -CA $D/ca.pem -CAkey $D/ca.key -CAcreateserial -days 30 -extfile $D/ext -out $D/s.pem 2>/dev/null
cp $D/ca.pem "$R/ca.pem"; chmod 644 $D/s.key
cat > $D/d.conf <<C
protocols = imap
base_dir = $D/run
log_path = $D/dovecot.log
ssl = required
ssl_cert = <$D/s.pem
ssl_key = <$D/s.key
mail_location = maildir:$D/mail
first_valid_uid = 1
passdb {
  driver = static
  args = password=clave
}
userdb {
  driver = static
  args = uid=$(id -u) gid=$(id -g) home=$D
}
service imap-login {
  inet_listener imap {
    port = 0
  }
}
namespace inbox {
  inbox = yes
  separator = /
  mailbox Trash {
    special_use = \Trash
    auto = create
  }
  mailbox Sent {
    special_use = \Sent
    auto = create
  }
  mailbox Drafts {
    special_use = \Drafts
    auto = create
  }
}
C
sudo systemctl stop dovecot 2>/dev/null || true
sudo dovecot -c $D/d.conf
cat > $D/smtp.py <<'P'
import ssl, time
from aiosmtpd.controller import Controller
from aiosmtpd.smtp import AuthResult
D = '/tmp/correo'
class H:
    async def handle_DATA(self, s, ses, env):
        open(f'{D}/enviado/{time.time()}.eml', 'wb').write(env.content); return '250 OK'
c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); c.load_cert_chain(f'{D}/s.pem', f'{D}/s.key')
k = Controller(H(), hostname='0.0.0.0', port=465, ssl_context=c, auth_required=True, auth_require_tls=False, authenticator=lambda *a: AuthResult(success=a[-1].password == b'clave'))
k.start()
while True: time.sleep(3600)
P
sudo env PYTHONPATH="$(python3 -c 'import aiosmtpd,os;print(os.path.dirname(os.path.dirname(aiosmtpd.__file__)))')" nohup "$(which python3)" $D/smtp.py > $D/smtp.log 2>&1 &
sleep 3
for p in 993 465; do echo | openssl s_client -connect 127.0.0.1:$p -CAfile $D/ca.pem 2>/dev/null | grep "Verify return code"; done
cat $D/smtp.log || true
