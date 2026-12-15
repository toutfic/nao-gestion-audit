package com.calinfo.naoaudit.assignment;

/** Présente le formulaire courant aux déposants ou publie une révision depuis le paramétrage administratif. */
public interface ReceiptSchemaService {
    ReceiptSchemaDto read();
    ReceiptSchemaDto update(ReceiptSchemaDto input);
}
