package edu.harvard.iq.dataverse;

import static edu.harvard.iq.dataverse.common.BundleUtil.getStringFromBundle;
import static java.util.Collections.emptyMap;
import static java.util.Collections.emptySet;
import static java.util.stream.Collectors.toMap;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.slf4j.LoggerFactory.getLogger;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.inject.Named;

import org.omnifaces.cdi.ViewScoped;
import org.primefaces.event.NodeExpandEvent;
import org.primefaces.model.TreeNode;
import org.slf4j.Logger;

import edu.harvard.iq.dataverse.dataverse.DataverseService;
import edu.harvard.iq.dataverse.engine.command.exception.PermissionException;
import edu.harvard.iq.dataverse.engine.command.exception.move.MoveException;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.dataverse.DataverseRepository;
import edu.harvard.iq.dataverse.search.dataverselookup.DataverseLookupService;
import edu.harvard.iq.dataverse.search.dataverselookup.LookupData;
import edu.harvard.iq.dataverse.search.dataversestree.NodeData;
import edu.harvard.iq.dataverse.search.dataversestree.NodesInfo;
import edu.harvard.iq.dataverse.search.dataversestree.SolrTreeService;
import edu.harvard.iq.dataverse.search.dataversestree.TreeNodeBrowser;
import edu.harvard.iq.dataverse.util.UIMessages;

@SuppressWarnings("serial")
@ViewScoped
@Named("MoveDataverseDialog")
public class MoveDataverseDialog implements Serializable {
	
	private final static Logger log = getLogger(MoveDataverseDialog.class);
	
    private SolrTreeService solrTreeService;
    private DataverseRequestServiceBean dataverseRequestService;
    private DataverseLookupService dataverseLookupService;
    private DataverseRepository dataverseRepo;
    private DataverseService dataverseService;

    private NodesInfo nodesInfo = new NodesInfo(emptyMap(), emptySet());
    private TreeNode selectedNode;
    private boolean force = false;

    private String treeFilter;
    private String prevTreeFilter;
    private TreeNodeBrowser treeNodeBrowser;
    private DataverseSession session;
    private UIMessages ui;
    
    private Dataverse dataverse;

    // -------------------- CONSTRUCTORS --------------------

    public MoveDataverseDialog() { }

    @Inject
    public MoveDataverseDialog(final SolrTreeService solrTreeService, 
    		final DataverseRequestServiceBean dataverseRequestService,
            final DataverseLookupService dataverseLookupService, 
            final DataverseRepository dataverseRepo,
            final DataverseSession session,
            final DataverseService dataverseService,
            UIMessages ui) {
    	
        this.solrTreeService = solrTreeService;
        this.dataverseRequestService = dataverseRequestService;
        this.dataverseLookupService = dataverseLookupService;
        this.dataverseRepo = dataverseRepo;
        this.session = session;
        this.dataverseService = dataverseService;
        this.ui = ui;
    }

    public TreeNode getRootNode() {
        return this.treeNodeBrowser != null ? this.treeNodeBrowser.getRootNode() : null;
    }

    public TreeNode getSelectedNode() {
        return this.selectedNode;
    }
    
    public void setSelectedNode(final TreeNode node) {
        this.selectedNode = node;
    }

    public String getTreeFilter() {
        return this.treeFilter;
    }

    public void setTreeFilter(final String filter) {
        this.treeFilter = filter;
    }
    
    public boolean isForce() {
        return this.force;
    }
    
    public void setForce(final boolean value) {
        this.force = value;
    }

    @PostConstruct
    public void init() {
        final Dataverse rootDataverse = this.dataverseRepo.findRoot();
        this.nodesInfo = this.solrTreeService.fetchNodesInfo(
        		this.dataverseRequestService.getDataverseRequest());
        this.treeNodeBrowser = new TreeNodeBrowser(rootDataverse, 
        		this.nodesInfo, this::loadParentDataverseId, this::fetchChildren);
    }
    
    public void setDataverse(final Dataverse dataverse) {
    	this.dataverse = dataverse;
    }

    public void onNodeExpand(final NodeExpandEvent event) {
        this.treeNodeBrowser.fetchChildNodes(event.getTreeNode());
    }
    
    public void executeTreeFilter() {
        if (this.prevTreeFilter != null && this.prevTreeFilter.equals(this.treeFilter)) {
            return;
        }

        this.treeNodeBrowser.resetRoot();

        if (this.treeFilter == null || this.treeFilter.length() < 3) {
            return;
        }

        final List<LookupData> results = this.dataverseLookupService.
        		fetchLookupDataByNameAndExtraDescription(this.treeFilter, EMPTY);
        if (results.isEmpty()) {
            return;
        }

        final Map<Long, Long> parentIdsCache = this.treeNodeBrowser.expandTreeTo(results.stream()
                .collect(toMap(LookupData::getId, LookupData::getParentId)));
        this.treeNodeBrowser.trimTree(parentIdsCache.keySet());

        this.prevTreeFilter = this.treeFilter;
    }

    public void move() {
    	if(this.session.isSuperUserLoggedIn()) {
            try {
            	final Long id = ((NodeData) this.selectedNode.getData()).getId();
            	final Dataverse target = this.dataverseRepo.getById(id);
            	this.dataverseService.move(this.dataverse, target, this.force);
            	this.ui.addSuccessMessage(getStringFromBundle(
                        "dashboard.datamove.dataverse.message.success", 
                        this.dataverse.getDisplayName(),
                        this.dataverse.getOwner().getDisplayName()));
            } catch (final PermissionException e) {
            	log.warn(e.getMessage(), e);
                this.ui.addErrorMessage(getStringFromBundle(
                        "dashboard.datamove.dataverse.message.insufficientPermissions"));
            } catch (final MoveException e) {
            	log.warn(e.getMessage(), e);
                this.ui.addErrorMessage(
                		getStringFromBundle(e.getDetails().get(0).getMessageKey()));
            } catch (final Exception e) {
            	log.warn(e.getMessage(), e);
                this.ui.addErrorMessage(getStringFromBundle(
                        "dashboard.datamove.dataverse.message.failure.summary"));
            }
    	} 
    }

    private Optional<Long> loadParentDataverseId(final Long id) {
        return this.dataverseRepo.findById(id)
                .map(Dataverse::getOwner)
                .map(Dataverse::getId);
    }

    private List<NodeData> fetchChildren(final Long id) {
        return this.solrTreeService.fetchNodes(id, this.nodesInfo);
    }
}