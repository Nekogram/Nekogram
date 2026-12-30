package org.telegram.messenger;

import org.telegram.tgnet.TLObject;
import org.telegram.tlgen.*;

public class SecureDocument extends TLObject {

    public SecureDocumentKey secureDocumentKey;
    public TLGen_SecureFile_secureFile secureFile;
    public String path;
    public TLGen_InputFile_inputFile inputFile;
    public byte[] fileSecret;
    public byte[] fileHash;
    public int type;

    public SecureDocument(SecureDocumentKey key, TLGen_SecureFile_secureFile file, String p, byte[] fh, byte[] secret) {
        secureDocumentKey = key;
        secureFile = file;
        path = p;
        fileHash = fh;
        fileSecret = secret;
    }
}
