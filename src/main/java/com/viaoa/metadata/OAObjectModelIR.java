package com.viaoa.metadata;

import com.viaoa.annotation.OAClass;
import com.viaoa.filter.OAAndFilter;
import com.viaoa.filter.OAEqualPathFilter;
import com.viaoa.filter.OAFilter;
import com.viaoa.hub.Hub;
import com.viaoa.hub.detail.HubRoot;
import com.viaoa.hub.merge.HubMerger;
import com.viaoa.hub.view.HubCombined;
import com.viaoa.hub.view.HubGroupBy;
import com.viaoa.lang.OAStr;
import com.viaoa.oa.OA;
import com.viaoa.object.OAObject;
import com.viaoa.runtime.OARuntime;

//qqqqqqqqqqqqqqqqqqqq COntext ONE or MANY decides Select,Add qqqqqqqqqqq
//qqqqqqq add OAFinder    


public class OAObjectModelIR<T extends OAObject> {
    protected Class<T> ctype;
    protected Hub<T> hubContext;
    protected Hub<T> hubChoices;  

    protected Hub<?> hubFrom;
    protected String fromLinkProperty;
    
    protected OA oaFrom;
    protected OAObjectInfo oiFrom;
    protected OALinkInfo liFrom;

    protected OA oa;
    protected OAObjectInfo oi;
    
    protected Hub<T> hubSelectFrom;
    protected boolean bUseForSearch;
    
    protected boolean bAutoCreated;
    protected String extraWhere;
    protected OAFilter<T> extraFilter;  //qqq was extraWhereFilter
    protected Hub<?> hubSelectWhere;  // for type=ManyPrivate, used by OASelect
    protected String selectWhereHubPath;  // for type=ManyPrivate, used by OASelect
    
    protected Hub<?> hubAdoptWhere;
    protected String adoptWhereLinkName;
    
    protected boolean bUsesFilters;
    protected boolean bUsesGroupBy;
    protected boolean bUsesRecursive;

    protected HubGroupBy<T, ?>[] hubGroupBys;
    protected Hub<T>[] hubFiltereds;
    protected Hub<T>[] hubRecursives;

    
    protected static enum Type {
        /*
        no hubContext, or hubChoices - creates a new hubContext, free to add/remove/search
        only hubContext - free to add/remove/search
        only hubChoices -  create a new hubContext, hubContext picks (multiselect) from hubChoices
        both - hubContext picks (multiselect) from hubChoices
        */
        None,
        
        /*
        hubContext is detail hub, hubChoices is for selecting and linked to hubFrom.linkProp
         */
        One,    
        
        /*
        based on hubFrom.hubMaster and hubFrom isLinkObjectFor
        HubContext will be many Hub, hubFrom will automatch (OMO linkProperty)
        HubChoices 
         */
        OMO, 
        
        /*
        HubContext is detail hub (multiselect), HubChoices is to select from.
         */
        Many,
        
        /*
        no detail hub, uses hubFrom.masterHub+path to contain search (ex: Customer.Orders search will only select Order with customer=customer)
         */
        ManyPrivate  
    }
    protected Type type;
    
    
    public OAObjectModelIR(
        Class<T> ctype, 
        Hub<T> hubContext, Hub<T> hubChoices, 
        final Hub<?> hubFrom, final String linkPropertyName, boolean bUseForSearch
    ) {
        this.ctype = ctype;
        this.hubContext = hubContext;
        this.hubChoices = hubChoices;
        this.hubFrom = hubFrom;
        this.fromLinkProperty = linkPropertyName;
        this.bUseForSearch = bUseForSearch;
        config();
    }


    protected void config() {
        configType();
        
        switch (type) {
        case None:
            configTypeNone(); 
            break;
        case One:
            configTypeOne();
            break;
        case OMO:
            configTypeOMO();
            break;
        case Many:
            configTypeMany();
            break;
        case ManyPrivate:
            configTypeManyPrivate();
            break;
        }
        
        configRecursiveAndFilters();
        configAdoptWhere();
    }


    protected void configType() {

        if (bUseForSearch && hubContext != null) {
            Hub<T> h = hubContext;
            if (h.getLinkHub(true) != null || h.getMasterHub() != null) {
                bUseForSearch = false;
            }
            else if (h.getSharedHub() != null) {
                bUseForSearch = false;
            }
            else if (h.getSelectLink() != null) {
                bUseForSearch = false;
            }
        }
        
        
        if (ctype == null) {
            if (hubContext != null) ctype = hubContext.getObjectClass();
            if (ctype == null) {
                if (hubChoices != null) ctype = hubChoices.getObjectClass();
                if (ctype == null && hubFrom != null && OAStr.isNotEmpty(fromLinkProperty)) {
                    Class<? extends OAObject> ct = hubFrom.getObjectClass();
                    if (ct != null) {
                        OA oa = OARuntime.oa(ct);
                        OALinkInfo li = oa.info(ct).getLinkInfo(fromLinkProperty);
                        if (li != null) ctype = li.getToClass();
                    }
                }
            }
        }
        if (ctype == null) {
            throw new IllegalArgumentException("ctype cant be determined");
        }
        
        if (hubFrom != null && OAStr.isNotEmpty(fromLinkProperty)) {
            oaFrom = OARuntime.oa(hubFrom);
            oiFrom = oaFrom.info(hubFrom);
            liFrom = oiFrom.getLinkInfo(fromLinkProperty);
            
            if (liFrom == null) {
                throw new IllegalArgumentException("Hub fromLinkProperty is invalid, hubFrom="+hubFrom+", fromLinkProperty="+fromLinkProperty);
            }
            if (!liFrom.getToClass().equals(ctype)) {
                throw new IllegalArgumentException("Hub fromLinkProperty.class does not match ctype");
            }
        }
        else if (hubContext != null) {
            Class<?> cx = hubContext.getObjectClass();
            if (cx != null && !ctype.equals(cx)) {
                if (!cx.equals(OAObject.class)) {
                    throw new IllegalArgumentException("HubContext.objectClass does not match ctype");
                }
            }
            Hub<?> hubMaster = hubContext.getMasterHub();
            if (hubMaster != null) {
                hubFrom = hubMaster;
                oaFrom = OARuntime.oa(hubMaster);
                oiFrom = oaFrom.info(hubMaster);
                liFrom = oaFrom.internal().hubs().detail().getLinkInfoFromMasterToDetail(hubContext);
                fromLinkProperty = liFrom.getName();
                if (liFrom.getToClass() == null) liFrom = null; // ex: HubGroupBy
                else if (!liFrom.getToClass().equals(ctype)) {
                    throw new IllegalArgumentException("HubContext.objectClass does not match ctype");
                }
            }
        }

        this.oa = OARuntime.oa(ctype);
        this.oi = oa.info(ctype);
        
        if (hubContext != null) {
            Class cx = hubContext.getObjectClass(); 
            if (cx == null || cx.equals(OAObject.class)) {
                oa.internal().hubs().data().setObjectClass(hubContext, ctype);
            }
        }
        
        if (liFrom == null) {
            type = Type.None;
        }
        else if (liFrom.getType() == OALinkInfo.TYPE_ONE) {
            // check OMO                
            Hub<?> hubMaster = hubFrom.getMasterHub();
            if (hubMaster != null && hubFrom.isLinkObjectFor(liFrom.getName())) {
                type = Type.OMO;
                if (hubContext != null &&  hubContext.getMasterHub() != null) {
                    throw new IllegalArgumentException("hubContext cant be detail for OMO");
                }
            }
            else {
                type = Type.One;
                Hub<T> hubx = hubFrom.getDetailHub(fromLinkProperty);
                if (hubContext != null) {
                    if (!oaFrom.internal().hubs().share().isUsingSameSharedHub(hubx, hubContext)) {
                        throw new IllegalArgumentException("hubFrom.detail and hubContext are not the same");
                    }
                }
                else {
                    hubContext = hubx;
                }
            }
        }
        else { // Many
            if (liFrom.getPrivateMethod()) {
                type = Type.ManyPrivate;
            }
            else {
                type = Type.Many;
                Hub<T> hubx = hubFrom.getDetailHub(fromLinkProperty);
                if (hubContext != null) {
                    if (!oaFrom.internal().hubs().share().isUsingSameSharedHub(hubx, hubContext)) {
                        throw new IllegalArgumentException("hubFrom.detail and hubContext are not the same");
                    }
                }
                else {
                    hubContext = hubx;
                }
            }
        }
    }

    protected void configTypeNone() {
        if (hubContext == null) hubContext = new Hub<>(ctype);
    }
    
    protected void configTypeOne() {
        bAutoCreated = liFrom.getAutoCreateNew();
        configSelectFromHub();
        if (hubSelectFrom != null) {
            hubChoices = hubSelectFrom;
        }
        if (hubChoices != null) {
            Hub<T> hubCombined = new Hub<>(ctype);
            new HubCombined(hubCombined, hubChoices, hubContext);
            hubChoices = hubCombined;
            hubChoices.setLinkHub(hubFrom, fromLinkProperty);
        }
        configExtraFilterAndWhereQuery();
    }

    protected void configTypeOMO() {
        OALinkInfo lix = oaFrom.internal().hubs().detail().getLinkInfoFromMasterObjectToDetail(hubFrom);
        String pp = lix.getName() + "." + liFrom.getName();
        if (hubContext == null) hubContext = new Hub<T>(ctype);
        new HubMerger(hubFrom.getMasterHub(), hubContext, pp);
        
        configSelectFromHub();
        if (hubSelectFrom != null) {
            hubChoices = hubSelectFrom;
        }
     
        if (hubChoices != null) {
            Hub<T> hubCombined = new Hub<>(ctype);
            new HubCombined(hubCombined, hubChoices, hubContext);
            hubChoices = hubCombined;
        }
        configExtraFilterAndWhereQuery();
    }

    protected void configTypeMany() {
        this.bAutoCreated = liFrom.getMatchHub() != null;

        configSelectFromHub();
        if (hubSelectFrom != null) {
            hubChoices = hubSelectFrom;
        }

        if (hubChoices != null) {
            Hub<T> hubCombined = new Hub<>(ctype);
            new HubCombined(hubCombined, hubChoices, hubContext);
            hubChoices = hubCombined;
        }
        configExtraFilterAndWhereQuery();
    }

    protected void configTypeManyPrivate() {
        if (hubContext == null) hubContext = new Hub<T>(ctype);
        this.hubSelectWhere = hubFrom;
        this.selectWhereHubPath = fromLinkProperty;
        configExtraFilterAndWhereQuery();
    }
    
    protected void configSelectFromHub() {
        if (liFrom != null) {
            String s = liFrom.getSelectFromPath();
            if (OAStr.isEmpty(s)) s = liFrom.getMergerPath();
            if (OAStr.isNotEmpty(s)) {
                hubSelectFrom = new Hub<>(ctype);
                new HubMerger(hubFrom, hubSelectFrom, s, false);
            }
        }        
    }
    
    protected void configExtraFilterAndWhereQuery() {
        if (liFrom == null) return;
        OAFilter<T> filter = null;
        
        String path = liFrom.getEqualPath();
        OALinkInfo liRev = liFrom.getReverseLinkInfo();
        if (liRev != null) {
            String path2 = liRev.getEqualPath();
            if (OAStr.isNotEmpty(path) || OAStr.isNotEmpty(path2)) {
                OAEqualPathFilter filterEqualPath = new OAEqualPathFilter(hubFrom, path, path2);
                if (filter == null) filter = filterEqualPath;
                else filter = new OAAndFilter(filter, filterEqualPath);
                extraFilter = filter;
            }
        }
        String filterName = liFrom.getFilterName();

        String s = liFrom.getSelectFromPath();
        if (OAStr.isNotEmpty(s)) {
            if (OAStr.isNotEmpty(filterName)) {
                if (OAStr.indexOf(s.toUpperCase(), ":" + filterName.toUpperCase(), true) >= 0) {
                    filterName = null;
                }
            }
        }

        if (OAStr.isNotEmpty(filterName)) {
            extraWhere = OAStr.append(extraWhere, ":" + filterName, " AND ");
        }
    }

    protected void configRecursiveAndFilters() {
        OALinkInfo liRecursive = oi.getRecursiveLinkInfo(OALinkInfo.MANY);
        bUsesRecursive = (liRecursive != null);
        
        if (bUsesRecursive) {
            hubRecursives = new Hub[OAObjectModel.Recursive_MaxSize];
        }
        
        String[] ss = oi.getGroupByPaths();
        bUsesGroupBy = ss != null && ss.length > 0;
        if (bUsesGroupBy) {
            hubGroupBys = new HubGroupBy[ss.length];
        }

        Class[] cs = null;
        OAClass oac = (OAClass) ctype.getAnnotation(OAClass.class);
        if (oac != null) {
            cs = oac.filterClasses();
        }
        bUsesFilters = cs != null && cs.length > 0;
        if (bUsesFilters) {
            hubFiltereds = new Hub[cs.length];
        }
    }

    protected void configAdoptWhere() {
        final Hub<?> hubLinkedTo = hubContext.getLinkHub(true);
        final OALinkInfo liLinkTo = hubLinkedTo == null ? null : hubLinkedTo.getOAObjectInfo().getLinkInfo(hubContext.getLinkPath(true));
        
        if (liLinkTo != null) {
            hubAdoptWhere = hubLinkedTo;
            adoptWhereLinkName = liLinkTo.getName();
//qqqqqqqqqq            
//            model.ir.oa.internal().hubs().select().adoptWhereHub(search.getSearchResults(), liLinkTo.getName(), hubLinkedTo);
        }
        else {
            Hub<?> hubMaster = hubContext.getMasterHub(); 
            OALinkInfo liMasterToDetail = null;
            
            if (hubMaster == null) {
                // might be O2M2O, which does not have a hubMaster (hubModel created using HubMerger from hubMaster)
                // example:  Order 1->M OrderContact M->1 Contact
                hubMaster = hubFrom;
                if (hubMaster != null) {
                    liMasterToDetail = oa.info(hubMaster).getLinkInfo(fromLinkProperty);
                }
            }
            else {
                liMasterToDetail = oa.internal().hubs().detail().getLinkInfoFromMasterObjectToDetail(hubContext);
            }
            if (liMasterToDetail != null && liMasterToDetail.getPrivateMethod()) {
                liMasterToDetail = null;
            }
            
            if (liMasterToDetail != null) {
                hubAdoptWhere = hubMaster;
                adoptWhereLinkName = liMasterToDetail.getName();
//qqqqqqqqq                
//                model.ir.oa.internal().hubs().select().adoptWhereHub(search.getSearchResults(), liMasterToDetail.getName(), hubMaster);
            }
        }        

    }
    
    
 
}
