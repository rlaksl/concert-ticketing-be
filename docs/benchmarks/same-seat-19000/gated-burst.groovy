import groovy.json.JsonOutput

def runDir = props.getProperty('burst.dir')
def summary
new URLClassLoader([new File('/gate.jar').toURI().toURL()] as URL[]).withCloseable { loader ->
    def sampler = loader.loadClass(props.getProperty('burst.sampler', 'GatedSeatBurst'))
    summary = sampler.getMethod('run', String, String, Integer.TYPE)
        .invoke(null, runDir, 'ticket-burst-app', 18080)
}
def json = JsonOutput.prettyPrint(JsonOutput.toJson(summary))
new File(runDir, 'burst-summary.json').text = json
SampleResult.setSuccessful(summary.httpResponses == 19000 &&
    summary.responseCodes.get('200') == 1 && summary.responseCodes.get('409') == 18999)
SampleResult.setResponseData(json, 'UTF-8')
println json
