function initDvJS() {
  
  function initGeo() {
    // Coordinates mapping in GEOBOX datafield
    const X1 = 'W';
    const Y1 = 'S';
    const X2 = 'E';
    const Y2 = 'N';
    const TEXT_AREA_COORDINATES = 'textAreaCoordinates'

    const MAX_ZOOM = 19;
    // Fitting the map to a single point or a small area would zoom in so far that nothing around the
    // shape is shown; the initial view stops at the zoom configured by :MapMaxFitZoom so that it gives
    // the place a geographical context. This one applies when the page does not provide it.
    const DEFAULT_MAX_FIT_ZOOM = 13;
    // A shape drawn smaller than this (in pixels) at the current zoom collapses into a dot that is easy
    // to miss, so a ring of a fixed size is drawn around it until the user zooms in far enough.
    const SMALL_SHAPE_PX = 10;
    const SMALL_SHAPE_RING = {
      radius: 8,
      weight: 3,
      color: '#3388ff',
      fillOpacity: 0.2,
      interactive: false
    };
    var bounds = [
      [-90, -180], // Southwest corner (near Antarctica)
      [80, 180]    // Northeast corner (near the Arctic)
    ];
    const READ_ONLY_INIT_MAP_OPTS = {
      center: [52.1145028, 19.4235611],
      zoom: 4,
      maxZoom: MAX_ZOOM,
      minZoom: 2,
    }
    const INIT_MAP_OPTS = {
      ...READ_ONLY_INIT_MAP_OPTS,
      editable: true,
      bounds: bounds,
      maxBounds:  bounds, // Restrict view to these bounds
      maxBoundsViscosity: 1.0 // Prevents dragging outside
    };

    const TILE_LAYER_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
    const TILE_LAYER_COPYRIGHT = '&copy; <a href="http://www.openstreetmap.org/copyright">OpenStreetMap</a>';

    // The MapTiler map is only a background for the Leaflet one, which is the one the user operates.
    // Its own controls must stay off: they would end up below Leaflet layers, partly within reach on
    // the map edge, and using them moves the background alone, away from the shapes drawn on it.
    function createMaptilerLayer(key) {
      return L.maptiler.maptilerLayer({
        maxZoom: MAX_ZOOM,
        apiKey: document.getElementById(key).getAttribute('data-tile-api-key'),
        style: L.maptiler.MapStyle.STREETS,
        navigationControl: false,
        geolocateControl: false
      });
    }

    // Initialize JSTS geometry factory
    var geoFactory = new jsts.geom.GeometryFactory();

    // Store value from input field
    function putValue(dataMap, key, field, value) {
      if (!isNaN(value) && value !== '') {
        let data = dataMap.get(key);
        data.values[field] = Number(value);
      }
    }

    // Mass initialization of maps (when section is shown/visible)
    function initializeAll(dataMap, keyPrefix, initializer) {
      for (const [key, data] of dataMap) {
        if (!key.startsWith(keyPrefix) || data.leafMapInitialized) {
          continue;
        }
        initializer(key, data);
        data.leafMapInitialized = true;
      }
    }

    function hasPolygonThreePointsOrMore(layer) {
      return layer.getLatLngs()[0].length >= 3;
    }

    function isSelfIntersecting(layer, currentGeo, isEditMode) {
      if (!hasPolygonThreePointsOrMore(layer)) {
        return false;
      }

      var latlngs = layer.getLatLngs()[0]; // Get polygon coordinates
      var coords = latlngs.map(function (latlng) {
          return new jsts.geom.Coordinate(latlng.lng, latlng.lat);
      });

      // add current geo only when drawing mode is on
      // used for move event to check new vertex location before creating
      if (currentGeo && isEditMode) {
        coords.push(new jsts.geom.Coordinate(currentGeo.lng, currentGeo.lat));
      }
      coords.push(coords[0]); // Close the polygon

      return isSelfIntersectingCoordinates(coords);
    }

    function isSelfIntersectingCoordinates(coordinates) {
     // Create JSTS polygon
      var linearRing = geoFactory.createLinearRing(coordinates);
      var polygon = geoFactory.createPolygon(linearRing);

      return !polygon.isSimple();
    }

    // MetadataView – methods & data for Dataset/Metadata tab

    // Only read-only maps get the ring: in edit forms every shape is editable, and its vertex handles
    // already keep even a tiny area visible.
    function watchSmallShapes(data) {
      data.smallShapeLayer = L.layerGroup().addTo(data.leafMap);
      data.leafMap.on('zoomend', function () {
        markSmallShapes(data);
      });
    }

    function markSmallShapes(data) {
      if (!data.smallShapeLayer) {
        return;
      }
      data.smallShapeLayer.clearLayers();
      const map = data.leafMap;
      data.polygonLayer.eachLayer(function (shape) {
        if (shape.getBounds && isDrawnTooSmall(map, shape.getBounds())) {
          L.circleMarker(shape.getBounds().getCenter(), SMALL_SHAPE_RING).addTo(data.smallShapeLayer);
        }
      });
    }

    function isDrawnTooSmall(map, bounds) {
      const size = map.project(bounds.getNorthEast()).subtract(map.project(bounds.getSouthWest()));
      return Math.max(Math.abs(size.x), Math.abs(size.y)) < SMALL_SHAPE_PX;
    }

    // Draw map with geobox rectangle (must be called only when the target div is visible!)
    function initializeMapInMetadataView(key, data) {
      data.leafMap = L.map(key, READ_ONLY_INIT_MAP_OPTS);
      let leafMap = data.leafMap;
      leafMap.invalidateSize();

      data.polygonLayer = L.layerGroup().addTo(leafMap);
      watchSmallShapes(data);
      updateMapCoordinates(data, data.values[TEXT_AREA_COORDINATES]) 
      if (document.getElementById(key).getAttribute('data-tile-type') == 'raster') {
        L.tileLayer(TILE_LAYER_URL, 
                    { maxZoom: MAX_ZOOM, attribution: TILE_LAYER_COPYRIGHT }).addTo(leafMap);
      } else {
        createMaptilerLayer(key).addTo(leafMap);
      }
    }

    let metadataMapsData = new Map();

    let metadataView = {
      prepare: function (key) {
        metadataMapsData.set(key, {
          leafMap: undefined,
          leafMapInitialized: false,
          values: {}
        });
      },

      putValue: function (key, field, value) {
        putValue(metadataMapsData, key, field, value);
      },
      storeCoordinates: function(key, value) {
        let data = metadataMapsData.get(key);
        data.values[TEXT_AREA_COORDINATES] = value;
      },
      initializeAll: function (keyPrefix) {
        initializeAll(metadataMapsData, keyPrefix, initializeMapInMetadataView);
      }
    }

    // EditView – methods & data for edit forms (also in search)

    let editMapsData = new Map();

    function onMarkerDragged(data) {
      if (!data || !data.markerA || !data.markerB) {
        return;
      }
      let bounds = L.latLngBounds([data.markerA.getLatLng(), data.markerB.getLatLng()]);
      data.selection.setBounds(bounds);
      centerMap(data, bounds);
      updateInputs(data);
    }
    
    function centerMap(data, bounds) {
      let extendedBounds = bounds.pad(0.1);
      data.leafMap.fitBounds(extendedBounds, { maxZoom: maxFitZoom(data.leafMap) });
    }

    function maxFitZoom(map) {
      const zoom = parseInt(map.getContainer().getAttribute('data-max-fit-zoom'), 10);
      if (isNaN(zoom)) {
        return DEFAULT_MAX_FIT_ZOOM;
      }
      return Math.min(Math.max(zoom, map.getMinZoom()), MAX_ZOOM);
    }

    function initializeMapInView(key, data) {
      const el = document.getElementById(key);
      const mapVisible = el && el.offsetParent !== null;
      if (!mapVisible) {
        return;
      }
      data.leafMap = L.map(key, INIT_MAP_OPTS);
      let map = data.leafMap;
      map.invalidateSize();

      data.polygonLayer = L.layerGroup().addTo(map);
      setupMapEventsHandlers(map, data);
      createBaseEditControls();
      activateDrawingTools(map, data)
      if (document.getElementById(key).getAttribute('data-tile-type') == 'raster') {
        L.tileLayer(TILE_LAYER_URL, 
                    { maxZoom: MAX_ZOOM, attribution: TILE_LAYER_COPYRIGHT }).addTo(map);
      } else {
        createMaptilerLayer(key).addTo(map);
      }
      this.updateMap(key);
    }

    function setupMapEventsHandlers(map, data) {
      map.on('editable:drawing:commit', function (e) {
        createdShape(e ,data);
      });
      map.on('editable:edited', function (e) {
        updateTextArea(e.layer, data);
      });
      map.on('editable:vertex:new', function (e) {
        updateTextArea(e.layer, data);
      });
      map.on('editable:vertex:deleted', function (e) {
        updateTextArea(e.layer, data);
      });

      // only Polygon event
      map.on('editable:vertex:dragend', function (e) {
        if (e.layer instanceof L.Rectangle || e.layer instanceof L.Marker) {
          return;
        }

        if (isSelfIntersecting(e.layer, e.latlng, map.editTools.drawing())) {
          e.vertex.delete();
          e.layer.setStyle({ color: '#3388ff' });
        }
      });

      // only Polygon event
      // cancel click for polygons and preventing creating new vertex
      map.on('editable:drawing:click', function (e) {
        if (e.layer instanceof L.Rectangle || e.layer instanceof L.Marker) {
          return;
        }

        if (isSelfIntersecting(e.layer, e.latlng, map.editTools.drawing())) {
          e.cancel();
        }
      });

      // only Polygon event
      // detect if polygon is self intersecting and change color of such polygon
      map.on('editable:drawing:move', function (e) {
        if (e.layer instanceof L.Rectangle || e.layer instanceof L.Marker) {
          return;
        }

        // for three points no need to check intersection
        // also dashed lines were not rendered properly when style was changed for 2,3 points
        if (!hasPolygonThreePointsOrMore(e.layer)) {
          return;
        }

        if (isSelfIntersecting(e.layer, e.latlng, map.editTools.drawing())) {
          e.layer.setStyle({ color: 'red' });
        } else {
          e.layer.setStyle({ color: '#3388ff' });
        }
      });
    }

    function activateDrawingTools(map, data) {
      if (data.drawTools.allowMarker) {
        createNewMarkerControl(map, data);
      }
      if (data.drawTools.allowPolygon) {
        createNewPolygonControl(map, data);
      }
      if (data.drawTools.allowRectangle) {
        createNewRectangleControl(map, data);
      }

      createTrashBinControl(map, data);

      if (data.drawTools.allowPolygon) {
        createMapEditInfoControl(map, data);
      }
    }

    function createBaseEditControls() {
      L.EditControl = L.Control.extend({
        options: {
          position: 'topleft',
          callback: null,
          kind: '',
          title: '',
          html: ''
         },
        onAdd: function (map) {
          var container = L.DomUtil.create('div', 'leaflet-control leaflet-bar'),
          link = L.DomUtil.create('a', '', container);

          link.href = '#';
          link.title = this.options.title ? this.options.title : 'Create a new ' + this.options.kind;
          link.innerHTML = this.options.html;
          L.DomEvent.on(link, 'click', L.DomEvent.stop)
                    .on(link, 'click', function () {
                      // If a draw is active, commit drawing
                      // function creteShape will be invoked which allow to clear shape
                      if (map.editTools.drawing()) {
                        // trigger event editable:drawing:commit
                        map.editTools.commitDrawing();
                      }

                      window.LAYER = this.options.callback.call(map.editTools);
                    }, this);

          return container;
        }
      });
    }

    function createNewMarkerControl(map, data) {
      L.NewMarkerControl = L.EditControl.extend({
        options: {
          position: 'topleft',
          callback: function () {
            clearMap(data);
            map.editTools.startMarker();
          },
          kind: 'marker',
          html: '<svg width="20" height="20" viewBox="0 0 100 100" style="margin-top:5px">' +
                  '<path d="M50,10 C70,10 80,30 50,90 C20,30 30,10 50,10 Z" fill="black" stroke="black" stroke-width="5"/>' +
                  '<circle cx="50" cy="35" r="10" fill="white" stroke="black" stroke-width="3"/>' +
                '</svg>'
        }
      });

      map.addControl(new L.NewMarkerControl());
    }

    function createNewPolygonControl(map, data) {
      L.NewPolygonControl = L.EditControl.extend({
        options: {
          position: 'topleft',
          callback: function () {
            clearMap(data);
            var polygon = map.editTools.startPolygon();
          },
          kind: 'polygon',
          html: '<svg width="20" height="20" viewBox="0 0 100 100" style="margin-top:5px">' +
                  '<polygon points="50,10 90,30 90,70 50,90 10,70 10,30" fill="black" stroke="black" stroke-width="5"/>' +
                '</svg>'
        }
      });

      map.addControl(new L.NewPolygonControl());
    }

    function createNewRectangleControl(map, data) {
      L.NewRectangleControl = L.EditControl.extend({
        options: {
          position: 'topleft',
          callback: function () {
            clearMap(data);
            map.editTools.startRectangle();
          },
          kind: 'rectangle',
          html: '<svg width="20" height="20" viewBox="0 0 100 100" style="margin-top:5px">' +
                  '<polygon points="10,10 90,10 90,90 10,90 10,10" fill="black" stroke="black" stroke-width="5"/>' +
                '</svg>'
        }
      });

      map.addControl(new L.NewRectangleControl());
    }

    function createTrashBinControl(map, data) {
      L.TrashBinControl = L.EditControl.extend({
        options: {
          position: 'topleft',
          callback: function () {
            clearMap(data);
          },
          title: 'Clear map',
          html: '<svg width="45" height="45" viewBox="0 0 100 100" style="margin-left:1px">' +
                 '<rect x="18" y="20" width="28" height="30" rx="3" ry="3" />' +
                 '<line x1="26" y1="20" x2="26" y2="15" />' +
                 '<line x1="38" y1="20" x2="38" y2="15" />' +
                 '<line x1="20" y1="15" x2="44" y2="15" />' +
                 '<rect x="22" y="10" width="20" height="5" rx="1" ry="1" />' +
                '</svg>'
         }
       });

       map.addControl(new L.TrashBinControl());
     }

    function createMapEditInfoControl(map, data) {
      L.MapEditInfoControl = L.EditControl.extend({
        options: {
          position: 'topright',
          callback: function () {
            var isVisible = map.description.style.display === 'block';
            map.description.style.display = isVisible ? 'none' : 'block';
          },
          title: 'Show/Hide info',
          html: `
            <svg width="45" height="45" viewBox="0 0 100 100" style="margin-left:1px">
              <circle cx="32" cy="32" r="25" fill="none" stroke="black" stroke-width="4"/>
              <path d="M 26.282 24.445 C 26.282 16.445 39.992 14.308 39.992 24.308 C 39.992 32.308 31.624 31.881 31.624 39.881" fill="none" stroke="black" stroke-width="6" stroke-linecap="round" stroke-linejoin="round"/>
              <circle cx="32" cy="48" r="2.5" fill="black"/>
            </svg>
`
        },
        onAdd: function (map) {
          var container = L.DomUtil.create('div', 'map-description-container');
          var button = L.EditControl.prototype.onAdd.call(this, map);
          container.appendChild(button);
          var description = L.DomUtil.create('div', 'map-description', container);

          description.innerHTML = `
              <div><strong>Instructions</strong></div>
              <p>To finish creating a polygon, you need to close it. You can do this by placing the final point on the same location as the first point of the polygon.</p>
              <p>If the polygon turns red while you are drawing it, the new segment would cause the shape to self-intersect. Self-intersecting polygons are not allowed. Move the point to a different location so that the polygon does not cross itself.</p>
        ` ;
          description.style.display = 'none';
          map.description = description;

          return container;
        }
      });

      map.addControl(new L.MapEditInfoControl());
    }

    function createdShape(e, data) {
        let layer = e.layer;
        data.polygonLayer.addLayer(layer);

        updateTextArea(layer, data);
    }

    function updateTextArea(layer, data) {
      const widgetVars = data.widgetVars;
      if (!PF(widgetVars['polygonGeo'])) {
        throw new Error('Missing dataset field supporting polygon edit: polygonGeo');
      }

      const geometry = layer.toGeoJSON().geometry.coordinates;

      const isPolygon = Array.isArray(geometry[0]);
      if (isPolygon) {
        if (data.advancedSearch) {
          result = normalizeToRectangle(geometry)
            .map(row => row.join(" "))
            .join("\n");
        } else {
          result = geometry[0].map(row => row.join(" ")).join("\n");
        }
      } else {
        result = geometry.join(" ");
      }
      PF(widgetVars['polygonGeo']).jq.val(result);
    }

    function clearMap(data) {
      data.polygonLayer.clearLayers();
      PF(data.widgetVars['polygonGeo']).jq.val("");
    }

    function normalizeToRectangle(coordinates) {
      const latList = coordinates[0].map(p => p[0]);
      const lonList = coordinates[0].map(p => p[1]);

      const minLat = Math.min(...latList);
      const maxLat = Math.max(...latList);
      const minLon = Math.min(...lonList);
      const maxLon = Math.max(...lonList);

      return [
       [maxLat, minLon],
       [maxLat, maxLon],
       [minLat, maxLon],
       [minLat, minLon],
       [maxLat, minLon]
      ];
    }

    function parseCoordinates(textCoordinates) {
      if (!textCoordinates) {
        return [];
      }

      const hasLetters = /[a-zA-Z]/.test(textCoordinates);
      if (hasLetters) {
        return [];
      }

      const cords = textCoordinates
        .trim()
        .split("\n")
        .map(line => line.trim().split(/\s+/).map(Number))
        .map(coord => [coord[1], coord[0]]);

        // validation
        const hasTwoNumericPoints = cords.every(cord =>
          Array.isArray(cord) &&
          cord.length === 2 &&
          cord.every(point => !isNaN(point))
        );
        const allPointsWithinBounds = cords.every(([lat, lon]) =>
          lat >= -90 && lat <= 90 &&
          lon >= -180 && lon <= 180
        );
        if (cords.length == 0 || !hasTwoNumericPoints || !allPointsWithinBounds) {
            return [];
        }

        return cords
    }
    
    function isSinglePoint(coordinates) {
        return Math.abs(coordinates[0][0] - coordinates[1][0]) < 0.000001 &&
                Math.abs(coordinates[0][1] - coordinates[1][1]) < 0.000001
    }

    // Draw on map: marker, line, polygon using list of coordinates
    // coordinates - excepted format, each line represent pair of longitude, latitude
    // e.q.
    // 1.112 41.12
    // 2.12 15.21
    function updateMapCoordinates(data, coordinates) {
      if (!data.polygonLayer) {
        return;
      }

      data.polygonLayer.clearLayers();
      if (!coordinates || coordinates.trim() === '') {
        return;
      }

      var cords = parseCoordinates(coordinates);
      if (cords.length == 0) {
          return;
      }

      var shape;
      if (cords.length == 1) {
          shape = L.marker(cords[0]).addTo(data.polygonLayer)
      } else if (cords.length == 2) {
          if(isSinglePoint(cords)) {
              shape = L.marker(cords[0]).addTo(data.polygonLayer)
          } else {
              shape = L.polyline(cords).addTo(data.polygonLayer)
          }
      } else if (cords.length >= 3) {
          if (isRectangleAxisAligned(cords)) {
            shape = L.rectangle(cords).addTo(data.polygonLayer);
          } else {
            var polygon = L.polygon(cords);
            if (isSelfIntersecting(polygon, null, false)) {
              console.log('updateMapCoordinates was not possible, polygon is self intersecting');
              return;
            }

            shape = polygon.addTo(data.polygonLayer);
          }
      }

      const bounds = L.latLngBounds(cords);
      centerMap(data, bounds);
      markSmallShapes(data);
    }

    // use html <template> with possibility to replace values from data
    // templateId - id of template
    // data - any json that will be used to replace placeholders {{placeholder}}
    function renderTemplate(templateId, data) {
        let template = document.getElementById(templateId).innerHTML;

        return template.replace(/\{\{(.*?)\}\}/g, (_, key) => {
            let keys = key.trim().split('.');
            // allow support nested placeholder {{test.test}}
            return keys.reduce((obj, k) => (obj && obj[k] !== undefined ? obj[k] : ''), data);
        });
    }

     // Checks if the given points form a rectangle or square
     // This method works only for axis-aligned rectangles (rectangles that are not rotated)
    function isRectangleAxisAligned(coordinates) {
      if (coordinates.length === 0) {
        return false;
      }

      coordinates = removeRedundantPoints(coordinates);
      if (coordinates.length !== 4) {
        return false;
      }

      // Order coordinates: [0] Top-left, [1] Top-right, [2] Bottom-left, [3] Bottom-right
      coordinates.sort((a, b) => b[0] - a[0] || a[1] - b[1]);
      const [topLeft, topRight, bottomLeft, bottomRight] = coordinates;

      const topSide = topRight[0] === topLeft[0];  // Top side should be horizontal
      const bottomSide = bottomRight[0] === bottomLeft[0]; // Bottom side should be horizontal
      const leftSide = topLeft[1] === bottomLeft[1]; // Left side should be vertical
      const rightSide = topRight[1] === bottomRight[1]; // Right side should be vertical

      return topSide && bottomSide && leftSide && rightSide;
    }

    function removeRedundantPoints(coordinates) {
      // Convert each point to a string format (e.g., "x,y") and use a Set to remove duplicates
      const uniqueSet = new Set(coordinates.map(point => `${point[0]},${point[1]}`));
      // Convert the Set back to an array
      return Array.from(uniqueSet).map(point => point.split(',').map(Number));
    }

    function createEmptyEntry() {
      return {
        leafMap: undefined,
        leafMapInitialized: false,
        drawTools: {
          allowMarker: false,
          allowRectangle: false,
          allowPolygon: false,
        },
        markerA: undefined,
        markerB: undefined,
        selection: undefined,
        values: {},
        widgetVars: {},
      };
    }

    let editView = {
      // Update position of markers and selection rectangle using the stored values
      updateMap: function(key) {
        let data = editMapsData.get(key);
        updateMapCoordinates(data, data.values[TEXT_AREA_COORDINATES])
        data.polygonLayer.eachLayer(function (shape) {
          shape.enableEdit();
        });
      },

      prepare: function(key) {
        if (editMapsData.has(key)) {
          // remove existing map on partial page update
          editMapsData.get(key).leafMap.remove();
        }
        var options = createEmptyEntry();
        options.drawTools.allowMarker = true
        options.drawTools.allowRectangle = true
        options.drawTools.allowPolygon = true
        editMapsData.set(key, options);
      },

      remove: function(key) {
        editMapsData.get(key).leafMap.remove();
        editMapsData.delete(key);
      },

      putValue: function(key, field, value) {
        putValue(editMapsData, key, field, value);
      },

      putWidgetVar: function(key, field, widgetVar) {
        let data = editMapsData.get(key);
        data.widgetVars[field] = widgetVar;
      },

      storeCoordinates: function(key, value) {
        let data = editMapsData.get(key);
        data.values[TEXT_AREA_COORDINATES] = value;
      },

      initializeAll: function(keyPrefix) {
        initializeAll(editMapsData, keyPrefix, initializeMapInView.bind(this));
      }
    }

    // SearchView – methods & data for advanced search form

    let searchMapsData = new Map();

    let searchView = {

      updateMap: function (key) {
        let data = searchMapsData.get(key);
        let coordinates = parseCoordinates(data.values[TEXT_AREA_COORDINATES]);
        if (isRectangleAxisAligned(coordinates)) {
          updateMapCoordinates(data, data.values[TEXT_AREA_COORDINATES]);
          data.polygonLayer.eachLayer(function (shape) {
            shape.enableEdit();
          });
        } else {
          data.polygonLayer.clearLayers();
        }
      },

      prepare: function(key) {
        if (key && searchMapsData.has(key)) {
          return;
        }

        let options = createEmptyEntry();
        options.drawTools.allowRectangle = true;
        options.advancedSearch = true;
        searchMapsData.set(key, options);
      },

      storeCoordinates: function(key, value) {
        let data = searchMapsData.get(key);
        data.values[TEXT_AREA_COORDINATES] = value;
      },

      putWidgetVar: function (key, field, widgetVar) {
        let data = searchMapsData.get(key);
        data.widgetVars[field] = widgetVar;
      },

      initializeAll: function(keyPrefix) {
        initializeAll(searchMapsData, keyPrefix, initializeMapInView.bind(this));
      },

      removeAll: function() {
        for (const data of searchMapsData.values()) {
          data.leafMap.remove();
        }
        searchMapsData.clear();
      }
    }

     // SearchResults – methods & data for search results

    let searchResultsData = new Map();

    function initializeMapSearchResults(key, data) {
      const mapOptions = Object.assign({}, INIT_MAP_OPTS, {
        maxZoom: MAX_ZOOM,
        zoom: 1.5,
        minZoom: 1,
        zoomSnap: 0.5
      });
      data.leafMap = L.map(key, mapOptions);
      let map = data.leafMap;
      data.polygonLayer = L.layerGroup().addTo(map);
      if (document.getElementById(key).getAttribute('data-tile-type') == 'raster') {
        L.tileLayer(TILE_LAYER_URL, 
                    { maxZoom: MAX_ZOOM, attribution: TILE_LAYER_COPYRIGHT }).addTo(map);
      } else {
        createMaptilerLayer(key).addTo(map);
      }
    }

    // call invalidateSize to re-render leaflet map
    function render(key, data) {
      let map = data.leafMap
      map.invalidateSize();
    }

    function onMarkerMouseOver(evt ,data, dataset) {
      data.polygonLayer.clearLayers();
      cords = dataset.coordinates.map(a => [a.latitude, a.longitude] )

      if (cords.length == 2) {
          L.polyline(cords).addTo(data.polygonLayer)
      } else if (cords.length >= 3) {
          L.polygon(cords).addTo(data.polygonLayer);
      }
    }

    let searchResults = {
      prepare: function (key) {
        searchResultsData.set(key, {
          leafMap: undefined,
          leafMapInitialized: false,
          markerDialogTemplate: 'mapMarkerDialogTemplate'
        });
      },
      initializeAll: function(keyPrefix) {
        initializeAll(searchResultsData, keyPrefix, initializeMapSearchResults.bind(this));
      },
      render: function(key) {
        let mapData = searchResultsData.get(key);
        render(key, mapData);
      },
      translation: function (key, fieldName, translation) {
        let mapData = searchResultsData.get(key);
        mapData[fieldName] = translation;
      },
      // value: representing geo marker coordinates with name
      // eq {"name": "test", "marker": {"latitude": 1, "longitude": 2}}
      addClusteredMarkers: function (key, field, value) {
        if (!value || value.length === 0) {
            return;
        }

        putValue(searchResultsData, key, field, value);
        let mapData = searchResultsData.get(key);
        var markers = L.markerClusterGroup();

        for (const dataset of value) {
            var marker = L.marker([dataset.marker.latitude, dataset.marker.longitude])
                .bindPopup(renderTemplate(mapData.markerDialogTemplate, dataset))
                .on('mouseover', function (evt) {
                    onMarkerMouseOver(evt, mapData, dataset);
                 })
                .on('mouseout', function (evt) {
                    mapData.polygonLayer.clearLayers();
                });
            markers.addLayer(marker);
        }

        mapData.leafMap.addLayer(markers);
      }
    }

    return {
      MetadataView: metadataView,
      EditView: editView,
      SearchView: searchView,
      SearchResults: searchResults,
    };
  }


  function initControlledVocabEnhancedInput() {
    // Helper function to find a scrollable element by traversing the DOM tree
    function findScrollableElement(element) {
      // Traverse the DOM tree and check if the element is scrollable
      while (element) {
        var e = $(element);
        if (   e.css('overflow') == 'scroll'
            || e.css('overflow') == 'auto'
            || e.css('overflowY') == 'scroll'
            || e.css('overflowY') == 'auto'
            || e.css('height') != 'none'
            || e.css('max-height') != 'none'
        ) {
          return element;
        } else {
          element = element.firstElementChild;  // Go deeper into the tree
        }
      }
      return null;  // No scrollable element found
    }
    function scrollToBottomOfScrollable(autoCompleteWidget) {
      if (autoCompleteWidget) {
        // Use a timeout to ensure the panel is visible and rendered
        setTimeout(function() {
          // Start from the widget's panel and traverse down the tree
          var panel = PF(autoCompleteWidget).panel;
          var children =  panel[0];
          if (panel) {
            var scrollableElement = findScrollableElement(children);
            if (scrollableElement) {
              // Scroll the element to the bottom
              scrollableElement.scrollTop = scrollableElement.scrollHeight;
            }
          }
        }, 500);
      }
    }
    let reopenAutocompleteSuggestions = {
      prepare: function (widgetVar) {
        var widget = PF(widgetVar);
        if (widget) {
          widget.searchWithDropdown();
          scrollToBottomOfScrollable(widgetVar);
        }
      }
    }
    return {
      EnhancedSelectView: reopenAutocompleteSuggestions,
    };
  }

  return {
    Geo: initGeo(),
    EnhancedSelect: initControlledVocabEnhancedInput()
  };

}
