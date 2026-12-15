package com.calinfo.naoaudit.catalogue;

import com.calinfo.naoaudit.common.DynamicListDto;

/** L'administration du portefeuille agit sur les futures réceptions. Les dossiers déjà reçus conservent leur routage. */
public interface OrganisationService {
    DynamicListDto<OrganisationResource> list(int start, int limit);
    OrganisationResource read(String id);
    OrganisationResource create(OrganisationResource input);
    OrganisationResource update(String id, OrganisationResource input);
}
