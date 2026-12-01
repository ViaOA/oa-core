package com.viaoa.metadata;

import com.viaoa.hub.Hub;
import com.viaoa.hub.link.HubSelectLink;
import com.viaoa.object.OAObject;
import com.viaoa.select.OASelect;

public class OAObjectSearchModel<T extends OAObject> {
    protected final OAObjectModel<T> model;

    protected Hub<T> hubSearchResults;

    protected OAObjectSearchModelIR<T> ir;

    protected Hub<T> hubView; // shared
    
    protected OAObjectSearchModel(final OAObjectModel<T> model) {
        this.model = model;
        ir = new OAObjectSearchModelIR<>(this); 
    }
    
    public Hub<T> getViewHub() {
        if (hubView == null) {
            hubView = new Hub<>(model.ir.ctype);
            if (hubSearchResults != null) hubView.setSharedHub(hubSearchResults);
            //qqqqqq else ...
        }
        return hubView;
    }
    
    public OAObjectModel<T> getModel() {
        return this.model;
    }

    public Hub<T> getSearchResults() {
        if (hubSearchResults == null) {
            hubSearchResults = new Hub<T>(model.ir.ctype);
            if (hubView != null && hubView.getSharedHub() == null) hubView.setSharedHub(hubSearchResults);
        }
        return hubSearchResults;
    }

    public void beforeInput() {
        // hook that is called before search input starts
    }

    public void performSearch() {
        performSearch(false);
    }

    /**
     * 
     * @param bSearchHubContext limit the scope of the search to objects in hubContext only.
     */
    public void performSearch(boolean bSearchHubContext) {
        if (bSearchHubContext && model.ir.bUseForSearch) {
            bSearchHubContext = false;
        }
        OASelect<T> sel = getSelect();
        ir.prepareForSelect(sel, bSearchHubContext);
        getSearchResults().select(sel);
    }
    
    public OASelect<T> getSelect() {
        OASelect<T> sel = new OASelect<>(model.ir.ctype);
        return sel;
    }
    
    public void clearResults() {
        cancelSelect();
        if (hubSearchResults != null) hubSearchResults.clear();
    }

    /**
     * Clear the search values.
     */
    public void clearSearchValues() {
    }
    
    public void cancelSelect() {
        getSearchResults().cancelSelect();
    }

    /**
     * Uses HubSelectLink to update wired Hubs.
     */
    public void updateUsingSearchResults() {
        Hub<T> hub = getSearchResults();
        if (hub != null) {
            HubSelectLink<T, ? extends OAObject> hsl = hub.getSelectLink();
            if (hsl != null) hsl.select();
        }        
    }
    
    public void updateUsingMultiSelect() {
        Hub<T> hub = model.getMultiSelectHub();
        if (hub != null) {
            HubSelectLink<T, ? extends OAObject> hsl = hub.getSelectLink();
            if (hsl != null) hsl.select();
        }        
    }


    /*
     * qqqqqqqqqqqqqqqq WIP ... more to do
     * 
     * recursive Hubs, root Hubs for trees ex: ItemModel.getItemCategoryHub,
     * getRootItemCategoryHub > ItemCategoryModel needs rootHub, and regular Hub
     * (recursive)
     * 
     * Calendar related ... example??
     * 
     * Need close()
     * 
     * The class creates: - HubSelectLink target listeners; - HubShareOnAOChange
     * source listeners; - SearchFrom new-list callbacks; - HubMergers. the
     * HubMergers are not retained. HubMerger itself supports close()
     * 
     */
}
