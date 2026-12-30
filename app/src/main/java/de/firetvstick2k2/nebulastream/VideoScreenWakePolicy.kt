package de.firetvstick2k2.nebulastream

/** Visible video only; no device-wide WakeLock and no change to the user's timeout. */
internal object VideoScreenWakePolicy {
    const val BROWSER_UNKNOWN = 0
    const val BROWSER_PLAYING = 1
    const val BROWSER_INACTIVE = 2

    fun playback(isPlaying: Boolean, playWhenReady: Boolean, buffering: Boolean, failed: Boolean, suppressed: Boolean): Boolean =
        !failed && !suppressed && (isPlaying || (playWhenReady && buffering))

    fun visibleVideo(isVideo: Boolean, activityVisible: Boolean, activePlayback: Boolean): Boolean =
        isVideo && activityVisible && activePlayback

    fun browser(status: Int, nativeFullscreen: Boolean, visible: Boolean): Boolean =
        visible && (status == BROWSER_PLAYING || (nativeFullscreen && status == BROWSER_UNKNOWN))

    // Inspect only the bounded visible HTML video playback state. Respect same-origin access.
    // Unknown cross-origin fullscreen: the native custom-view lifetime is the narrow fallback.
    val browserVideoStateScript = """
        (function() {
          var known=false, videos=0, frames=0;
          function visible(node, doc) {
            var r=node.getBoundingClientRect(), w=doc.documentElement.clientWidth, h=doc.documentElement.clientHeight;
            var css=doc.defaultView.getComputedStyle(node);
            return r.width>=100 && r.height>=56 && r.bottom>0 && r.right>0 && r.top<h && r.left<w &&
              css.visibility!=='hidden' && css.display!=='none' && css.opacity!=='0';
          }
          function inspect(doc, depth) {
            if(!doc||!doc.documentElement)return false;
            var list=doc.getElementsByTagName('video');
            for(var i=0;i<list.length&&videos<64;i++){
              videos++;
              var v=list[i];
              if(!visible(v,doc)||!v.videoWidth)continue;
              known=true;
              if(!v.paused&&!v.ended&&v.readyState>=2)return true;
            }
            if(depth<2){
              var children=doc.getElementsByTagName('iframe');
              for(var j=0;j<children.length&&frames<12;j++){
                frames++;
                try{if(visible(children[j],doc)&&inspect(children[j].contentDocument,depth+1))return true;}catch(e){}
              }
            }
            return false;
          }
          try{return inspect(document,0)?1:(known?2:0);}catch(e){return 0;}
        })()
    """.trimIndent()
}
