import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Arrays;

public final class SignManifest {
 public static void main(String[] args) throws Exception {
  if(args.length!=4)throw new IllegalArgumentException("Expected keystore, payload, signature output, expected public certificate.");
  String configured=System.getenv("ROOK_SIGNING_PASSWORD");
  if(configured==null)throw new IllegalStateException("Rook signing password unavailable.");
  char[] password=configured.toCharArray();
  try {
   KeyStore store=KeyStore.getInstance("PKCS12");
   try(InputStream in=Files.newInputStream(Path.of(args[0]))){store.load(in,password);}
   if(!Arrays.equals(store.getCertificate("rook").getEncoded(),Files.readAllBytes(Path.of(args[3]))))
    throw new IllegalStateException("PC release key differs from the pinned public certificate.");
   Signature signer=Signature.getInstance("SHA256withRSA");
   signer.initSign((PrivateKey)store.getKey("rook",password));
   signer.update(Files.readAllBytes(Path.of(args[1])));
   Files.write(Path.of(args[2]),signer.sign());
  } finally {Arrays.fill(password,'\0');}
 }
}
