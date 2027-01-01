/* Aalto XML processor
 *
 * Copyright (c) 2006- Tatu Saloranta, tatu.saloranta@iki.fi
 *
 * Licensed under the License specified in the file LICENSE which is
 * included with the source code.
 * You may not use this file except in compliance with the License.
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.fasterxml.aalto.out;

import java.util.ArrayList;
import java.util.List;

import javax.xml.namespace.QName;
import javax.xml.stream.*;

import org.codehaus.stax2.ri.typed.AsciiValueEncoder;

import com.fasterxml.aalto.impl.ErrorConsts;

/**
 * Concrete implementation of {@link StreamWriterBase}, which
 * implements basic namespace-aware, non repairing functionality.
 */
public final class NonRepairingStreamWriter
    extends StreamWriterBase
{
    /**
     * Prefix/URI pairs set by caller when the current element is an empty element
     * that is still open; <code>null</code> if none.
     */
    private List<String> _retainedBindings;

    /*
    /**********************************************************************
    /* Construction, init
    /**********************************************************************
     */

    public NonRepairingStreamWriter(WriterConfig cfg, XmlWriter writer,
                                    WNameTable symbols)
    {
        super(cfg, writer, symbols);
    }

    /*
    /**********************************************************************
    /* Implementations of abstract methods from base class, Stax 1.0 methods
    /**********************************************************************
     */

    @Override
    public void setDefaultNamespace(String uri)
        throws XMLStreamException
    {
        _currElem.setDefaultNsURI(uri);
        _retainIfPendingEmpty("", uri);
    }

    @Override
    public void _setPrefix(String prefix, String uri)
    {
        _currElem.addPrefix(prefix, uri);
        _retainIfPendingEmpty(prefix, uri);
    }

    /**
     * Bindings set by caller when an empty element is still open may be meant for
     * the next element, so they need to be retained when empty element gets closed.
     * They can not be added to the parent before that, as parent and child
     * share storage for bindings.
     */
    private void _retainIfPendingEmpty(String prefix, String uri)
    {
        if (_stateStartElementOpen && _stateEmptyElement) {
            if (_retainedBindings == null) {
                _retainedBindings = new ArrayList<String>();
            }
            _retainedBindings.add(prefix);
            _retainedBindings.add(uri);
        }
    }

    @Override
    protected void _closeStartElement(boolean emptyElem)
        throws XMLStreamException
    {
        super._closeStartElement(emptyElem);
        if (_retainedBindings != null) {
            final List<String> bindings = _retainedBindings;
            _retainedBindings = null;
            for (int i = 0; i < bindings.size(); i += 2) {
                String prefix = bindings.get(i);
                if (prefix.isEmpty()) {
                    _currElem.setDefaultNsURI(bindings.get(i+1));
                } else {
                    _currElem.addPrefix(prefix, bindings.get(i+1));
                }
            }
        }
    }

    //public void writeAttribute(String localName, String value)
    
    @Override
    public void writeAttribute(String nsURI, String localName, String value)
        throws XMLStreamException
    {
        if (!_stateStartElementOpen) {
            throwOutputError(ErrorConsts.WERR_ATTR_NO_ELEM);
        }
        WName name;
        String prefix;
        if (nsURI == null || nsURI.length() == 0) {
            name = _symbols.findSymbol(localName);
            prefix = "";
        } else {
            prefix = _currElem.getExplicitPrefix(nsURI, _rootNsContext);
            if (prefix == null) {
                throwOutputError("Unbound namespace URI '"+nsURI+"'");
            }
            name = _symbols.findSymbol(prefix, localName);
        }
        if (_validator != null) {
            value = _validateAttribute(localName,
                    (nsURI == null) ? "" : nsURI, prefix, value);
        }
        _writeAttribute(name, value);
    }

    @Override
    public void writeAttribute(String prefix, String nsURI,
                               String localName, String value)
        throws XMLStreamException
    {
        if (!_stateStartElementOpen) {
            throwOutputError(ErrorConsts.WERR_ATTR_NO_ELEM);
        }
        WName name = (prefix == null || prefix.length() == 0)
            ? _symbols.findSymbol(localName)
            : _symbols.findSymbol(prefix, localName);
        if (_validator != null) {
            value = _validateAttribute(localName,
                    (nsURI == null) ? "" : nsURI,
                    (prefix == null) ? "" : prefix, value);
        }
        _writeAttribute(name, value);
    }

    @Override
    public void writeDefaultNamespace(String nsURI)
        throws XMLStreamException
    {
        if (!_stateStartElementOpen) {
            throwOutputError(ErrorConsts.WERR_NS_NO_ELEM);
        }
        _writeDefaultNamespace(nsURI);
        /* 31-Jan-2008, tatus: Stax TCK expects an implicit prefix
         *  addition binding. So let's do that, then
         */
        _currElem.setDefaultNsURI(nsURI);
    }

    //public void writeDTD(String dtd)

    //public void writeEmptyElement(String localName)

    @Override
    public void writeEmptyElement(String nsURI, String localName)
        throws XMLStreamException
    {
        _closePendingEmptyElement();
        String prefix = _currElem.getPrefix(nsURI);
        if (prefix == null) {
            throwOutputError("Unbound namespace URI '"+nsURI+"'");
        }
        WName name;
        if (prefix.length() == 0) {
            name = _symbols.findSymbol(localName);
            prefix = null;
        } else {
            name = _symbols.findSymbol(prefix, localName);
        }
        _verifyStartElement(prefix, localName);
        _validateElementStart(localName, nsURI, prefix);
        _writeStartTag(name, true, nsURI);
    }

    @Override
    public void writeEmptyElement(String prefix, String localName, String nsURI)
        throws XMLStreamException
    {
        _verifyStartElement(prefix, localName);
        WName name;
        if (prefix == null || prefix.length() == 0) {
            name = _symbols.findSymbol(localName);
        } else {
            name = _symbols.findSymbol(prefix, localName);
        }
        _validateElementStart(localName, nsURI, prefix);
        _writeStartTag(name, true, nsURI);
    }

    @Override
    public void writeNamespace(String prefix, String nsURI)
        throws XMLStreamException
    {
        if (prefix == null || prefix.length() == 0) {
            writeDefaultNamespace(nsURI);
            return;
        }
        if (!_stateStartElementOpen) {
            throwOutputError(ErrorConsts.WERR_NS_NO_ELEM);
        }
        _writeNamespace(prefix, nsURI);
        // 31-Jan-2008, tatus: Stax TCK expects an implicit prefix
        //  addition binding. So let's do that, then
        _verifyPrefixBinding(prefix, nsURI);
        _currElem.addPrefix(prefix, nsURI);
    }

    //public void writeStartElement(String localName)

    @Override
    public void writeStartElement(String nsURI, String localName)
        throws XMLStreamException
    {
        _closePendingEmptyElement();
        String prefix = _currElem.getPrefix(nsURI);
        if (prefix == null) {
            throwOutputError("Unbound namespace URI '"+nsURI+"'");
        }
        WName name;
        if (prefix.length() == 0) {
            name = _symbols.findSymbol(localName);
            prefix = null;
        } else {
            name = _symbols.findSymbol(prefix, localName);
        }
        _verifyStartElement(prefix, localName);
        _validateElementStart(localName, nsURI, prefix);
        _writeStartTag(name, false, nsURI);
    }

    @Override
    public void writeStartElement(String prefix, String localName,
                                  String nsURI)
        throws XMLStreamException
    {
        _verifyStartElement(prefix, localName);
        WName name;
        if (prefix == null || prefix.length() == 0) {
            name = _symbols.findSymbol(localName);
        } else {
            name = _symbols.findSymbol(prefix, localName);
        }
        _validateElementStart(localName, nsURI, prefix);
        _writeStartTag(name, false, nsURI);
    }

    /*
    /**********************************************************************
    /* Implementations of abstract methods from base class, Stax2 Typed API Access (v3.0)
    /**********************************************************************
     */

    @Override
    public void writeTypedAttribute(String prefix, String nsURI, String localName,
                                    AsciiValueEncoder enc)
        throws XMLStreamException
    {
        if (!_stateStartElementOpen) {
            throwOutputError(ErrorConsts.WERR_ATTR_NO_ELEM);
        }
        WName name = (prefix == null || prefix.length() == 0)
            ? _symbols.findSymbol(localName)
            : _symbols.findSymbol(prefix, localName);
        if (_validator != null) {
            // Encoder is single-use; materialize, validate, then write as String.
            _writeAttribute(name, _validateAttribute(localName,
                    (nsURI == null) ? "" : nsURI,
                    (prefix == null) ? "" : prefix, _encoderToString(enc)));
        } else {
            _writeAttribute(name, enc);
        }
    }

    @Override
    protected String _serializeQName(QName name)
    {
        String prefix = name.getPrefix();
        String local = name.getLocalPart();
        if (prefix == null || prefix.length() == 0) {
            return local;
        }
        // Not efficient... but should be ok
        return prefix + ":" + local;
    }
}
