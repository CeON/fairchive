package edu.harvard.iq.dataverse.search.response;

import static edu.harvard.iq.dataverse.common.BundleUtil.getCurrentLocale;
import static edu.harvard.iq.dataverse.common.BundleUtil.getStringFromBundle;
import static edu.harvard.iq.dataverse.common.BundleUtil.getStringFromNonDefaultBundle;
import static java.lang.String.format;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isNotBlank;
import static org.apache.commons.lang3.StringUtils.stripAccents;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.common.collect.Lists;

import edu.harvard.iq.dataverse.persistence.datafile.license.LicenseRepository;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetFieldType;
import edu.harvard.iq.dataverse.search.SearchFields;
import edu.harvard.iq.dataverse.search.index.IndexedTermOfUse;

public class FacetLocaleNameResolver {

    public static final String FACETBUNDLE_MASK_GROUP_AND_VALUE = "facets.search.fieldtype.%s.%s.label";
    public static final String FACETBUNDLE_MASK_VALUE = "facets.search.fieldtype.%s.label";
    private static final String FACETBUNDLE_MASK_DVCATEGORY_VALUE = "dataverse.type.selectTab.%s";

    private final  LicenseRepository licenseRepository;
    private final Map<String, DatasetFieldType> fieldIndex;

    public FacetLocaleNameResolver(final LicenseRepository licenseRepository, 
    		final Map<String, DatasetFieldType> index) {
    	
        this.licenseRepository = licenseRepository;
        this.fieldIndex = index;
    }

    public String getLocaleFacetCategoryName(final String facetCategoryName) {
    	
        final String formattedFacetFieldName = removeSolrFieldSuffix(facetCategoryName);

        if (this.fieldIndex.containsKey(formattedFacetFieldName)) {
            return getDatasetFieldFacetCategoryName(this.fieldIndex.get(formattedFacetFieldName));
        } else {
            return getNonDatasetFieldFacetCategoryName(facetCategoryName);
        }
    }

    public String getLocaleFacetLabelName(final String facetLabelName, 
    		final String facetCategoryName) {
    	
        final String formattedFacetCategoryName = removeSolrFieldSuffix(facetCategoryName);
        final String formattedFacetLabelName = toBundleNameFormat(facetLabelName);

        if (this.fieldIndex.containsKey(formattedFacetCategoryName)) {
            return getDatasetFieldFacetLabelName(facetLabelName, 
            		formattedFacetLabelName, this.fieldIndex.get(formattedFacetCategoryName));
        } else {
            return getNonDatasetFieldFacetLabelName(facetLabelName, formattedFacetCategoryName);
        }
    }

    private String getDatasetFieldFacetCategoryName(final DatasetFieldType matchedDatasetField) {
    	
        if (matchedDatasetField.isFacetable() && !matchedDatasetField.isHasParent()) {
            final String key = format(FACETBUNDLE_MASK_VALUE, matchedDatasetField.getName());
            return Optional.ofNullable(getStringFromBundle(key))
                    .filter(name -> !name.isEmpty())
                    .orElse(matchedDatasetField.getDisplayName());
        } else {
        	return matchedDatasetField.getDisplayName();
        }
    }

    private String getNonDatasetFieldFacetCategoryName(final String facetCategoryName) {
    	
        if(facetCategoryName.equals(SearchFields.TYPE)) {
            return facetCategoryName;
        } else {
        	final String key = format(FACETBUNDLE_MASK_VALUE, facetCategoryName);
        	return getStringFromBundle(key);
        }
    }

    private String getDatasetFieldFacetLabelName(final String facetLabelName,
    		final String formattedFacetLabelName, 
    		final DatasetFieldType matchedDatasetField) {
    	
        if (matchedDatasetField.isControlledVocabulary()) {
            final String key = "controlledvocabulary." + matchedDatasetField.getName() 
            	+ '.' + formattedFacetLabelName;
            final String bundleName = matchedDatasetField.getMetadataBlock().
            		getName().toLowerCase();
            
            final String facetLabelTranslation = getStringFromNonDefaultBundle(key, bundleName);
            if (isNotBlank(facetLabelTranslation)) {
                return facetLabelTranslation;
            }
        }
        return facetLabelName;
    }

    private String getNonDatasetFieldFacetLabelName(final String facetLabelName, 
    		final String formattedFacetCategoryName) {
    	
        final String formattedFacetLabelName = toBundleNameFormat(facetLabelName);
        final List<String> translatableNonDictionaryFacets = 
        		Lists.newArrayList(SearchFields.PUBLICATION_STATUS,
                SearchFields.DATAVERSE_CATEGORY, SearchFields.FILE_TYPE, 
                SearchFields.ACCESS);

        if(translatableNonDictionaryFacets.contains(formattedFacetCategoryName)) {
            if(formattedFacetCategoryName.equals(SearchFields.DATAVERSE_CATEGORY)) {
                final String key = format(FACETBUNDLE_MASK_DVCATEGORY_VALUE, 
                		formattedFacetLabelName);
                return getStringFromBundle(key);
            }
            final String key = format(FACETBUNDLE_MASK_GROUP_AND_VALUE, 
            		formattedFacetCategoryName, formattedFacetLabelName);
            return getStringFromBundle(key);
        }

        if(formattedFacetCategoryName.equals(SearchFields.METADATA_SOURCE) && 
        		formattedFacetLabelName.equals("harvested")) {
            return getStringFromBundle(formattedFacetLabelName);
        }

        if(formattedFacetCategoryName.equals(SearchFields.LICENSE)) {
            return this.licenseRepository.findLicenseByName(facetLabelName)
                .map(l -> l.getLocalizedName(getCurrentLocale()))
                .orElseGet(() -> {
                    final String label = getStringFromBundle(
                    		IndexedTermOfUse.getLabelFromName(facetLabelName));
                    return isBlank(label) ? facetLabelName : label;
                });
        }

        return facetLabelName;
    }

    private String removeSolrFieldSuffix(String name) {
    	
        if(name.endsWith("_ss")) {
            name = name.substring(0, name.length() - 3);
        } else if (name.endsWith("_s")) {
            name = name.substring(0, name.length() - 2);
        }
        return name;
    }

    /**
     * if exist, multi word bundle names are connected with underscores and formatted toLowerCase
     * @param name text for which we want to create its bundle name
     * @return text with replaced spaces with underscores, and leading/trailing whitespaces removed, toLowerCased
     */
    private String toBundleNameFormat(final String name) {
    	
        return stripAccents(name.toLowerCase().replace(' ', '_'));
    }
}
